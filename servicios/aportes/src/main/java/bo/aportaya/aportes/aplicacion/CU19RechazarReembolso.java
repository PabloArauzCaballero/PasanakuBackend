package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.RechazoDeReembolsoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-19 · un reembolso pedido que no se va a hacer (condicion 160). Lo rechaza otra persona del cargo, o lo retira quien lo pidio;
 * no mueve plata ni registra asiento, y lo que tomaba del pago queda libre porque el tope no cuenta lo rechazado
 * ({@link PagoRepositorio#reembolsadoDe}). Es final: se puede pedir otro.
 */
@Service
public class CU19RechazarReembolso {

    static final int MOTIVO_MINIMO = 20;

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final RechazoDeReembolsoRepositorio rechazos;
    private final AuditoriaRepositorio auditoria;
    private final Reloj reloj;
    private final InteresEnElReembolso interes;
    private final TransactionTemplate transaccion;
    private final Outbox outbox = new Outbox("aportes");

    public CU19RechazarReembolso(
            Datos datos,
            PagoRepositorio pagos,
            ObligacionRepositorio obligaciones,
            RechazoDeReembolsoRepositorio rechazos,
            AuditoriaRepositorio auditoria,
            Reloj reloj,
            InteresEnElReembolso interes,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.rechazos = rechazos;
        this.auditoria = auditoria;
        this.reloj = reloj;
        this.interes = interes;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** {@code delCargo}: tiene el permiso de autorizar. Sin el, solo retira el suyo: el ajeno se contesta como inexistente. */
    public void rechazar(UUID reembolsoId, String motivo, boolean delCargo, ContextoSesion ctx) {
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(19, 8), "El motivo del rechazo tiene que explicar que paso, no resumirlo.");
        }
        // R-BIL-57: igual que al aprobar. Quien no es del cargo solo retira el suyo y no necesita esta pregunta.
        Optional<UUID> titular = delCargo ? interes.titularDeLaCuota(reembolsoId, ctx) : Optional.empty();
        transaccion.executeWithoutResult(t -> cerrar(reembolsoId, limpio, delCargo, titular, ctx));
    }

    private void cerrar(UUID reembolsoId, String limpio, boolean delCargo, Optional<UUID> titular, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            var reembolso = pagos.verReembolso(dsl, reembolsoId)
                    .filter(r -> delCargo || r.solicitadoPor().equals(ctx.usuarioId()))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(19, 3), "Ese reembolso no existe."));
            boolean suyo = reembolso.solicitadoPor().equals(ctx.usuarioId());
            if (!suyo) {
                interes.exigirQueNoTengaParte(dsl, reembolso.pagoId(), titular, ctx.usuarioId());
            }
            // El mismo candado que autorizar, reversar y cerrar: se resuelven de a uno, en el mismo orden (R8-23).
            obligaciones.bloquear(
                    dsl, pagos.ver(dsl, reembolso.pagoId()).orElseThrow().obligacionId());
            if (!rechazos.rechazar(dsl, reembolsoId, ctx.usuarioId(), limpio, ahora)) {
                if (rechazos.loRechazo(dsl, reembolsoId, ctx.usuarioId())) {
                    return null; // el mismo pedido otra vez
                }
                throw new ErrorDeNegocio(CodigoError.de(19, 3), "Ese reembolso ya no esta solicitado.");
            }
            avisarAlCaso(dsl, reembolsoId, suyo, ahora, ctx);
            auditoria.registrar(
                    dsl,
                    "reembolso",
                    reembolsoId,
                    "RECHAZO",
                    ctx.usuarioId(),
                    ctx.rol(),
                    UUID.fromString(ctx.traza().id()),
                    null,
                    "{\"estado\":\"RECHAZADO\",\"retirado\":%s}".formatted(suyo),
                    limpio,
                    ahora);
            return null;
        });
    }

    /** A quien atiende el caso del que vino. Identificadores y motivo codificado: ni importe ni el texto del rechazo. */
    private void avisarAlCaso(
            DSLContext dsl, UUID reembolsoId, boolean retirado, OffsetDateTime ahora, ContextoSesion ctx) {
        rechazos.casoDe(dsl, reembolsoId)
                .ifPresent(caso -> outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "aportes.reembolso_rechazado",
                                "reembolso",
                                reembolsoId,
                                Map.of(
                                        "reembolsoId", reembolsoId.toString(),
                                        "origenClase", caso.origen().clase(),
                                        "origenId", caso.origen().id().toString(),
                                        "motivo", caso.motivo(),
                                        "retirada", Boolean.toString(retirado),
                                        "rechazadaPor", ctx.usuarioId().toString(),
                                        "rechazadaEn", ahora.toString()),
                                UUID.fromString(ctx.traza().id()))));
    }
}
