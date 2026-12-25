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
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public CU19RechazarReembolso(
            Datos datos,
            PagoRepositorio pagos,
            ObligacionRepositorio obligaciones,
            RechazoDeReembolsoRepositorio rechazos,
            AuditoriaRepositorio auditoria,
            Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.rechazos = rechazos;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /** {@code delCargo}: tiene el permiso de autorizar. Sin el, solo retira el suyo: el ajeno se contesta como inexistente. */
    @Transactional
    public void rechazar(UUID reembolsoId, String motivo, boolean delCargo, ContextoSesion ctx) {
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < MOTIVO_MINIMO) {
            throw new ErrorDeNegocio(
                    CodigoError.de(19, 8), "El motivo del rechazo tiene que explicar que paso, no resumirlo.");
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            var reembolso = pagos.verReembolso(dsl, reembolsoId)
                    .filter(r -> delCargo || r.solicitadoPor().equals(ctx.usuarioId()))
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(19, 3), "Ese reembolso no existe."));
            boolean suyo = reembolso.solicitadoPor().equals(ctx.usuarioId());
            // El mismo candado que autorizar, reversar y cerrar: se resuelven de a uno, en el mismo orden (R8-23).
            obligaciones.bloquear(
                    dsl, pagos.ver(dsl, reembolso.pagoId()).orElseThrow().obligacionId());
            if (!rechazos.rechazar(dsl, reembolsoId, ctx.usuarioId(), limpio, ahora)) {
                if (rechazos.loRechazo(dsl, reembolsoId, ctx.usuarioId())) {
                    return null; // el mismo pedido otra vez
                }
                throw new ErrorDeNegocio(CodigoError.de(19, 3), "Ese reembolso ya no esta solicitado.");
            }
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
}
