package bo.aportaya.nucleofinanciero.aplicacion;

import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.SERVICIO_PUBLICIDAD;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.comoOperacion;
import static bo.aportaya.nucleofinanciero.aplicacion.ReglasDeEjecucion.exigirServicio;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReclamoDeRetencionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReclamoDeRetencionRepositorio.Reclamo;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio.Retencion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-13 / CU-139 · el negocio dice que entrego y el cliente no lo confirma: mientras hay un reclamo, la plata no vence sola ni la
 * cancela nadie. Quien resuelve (soporte, por {@code publicidad}) la paga al negocio o la devuelve al cliente, una sola vez.
 * La decision es de una persona; aca solo se ejecuta (regla 91.4). Si mientras tanto el cliente muestra su codigo, el pago
 * de siempre ({@link CU13PagarAlAliado}) cierra el reclamo.
 */
@Service
public class CU13ReclamoDeCompra {

    /** El motivo con que {@code retencion_liberada} cuenta que la libero una decision y no el vencimiento. */
    static final String RECLAMO_RESUELTO = "RECLAMO_RESUELTO";

    private final Datos datos;
    private final ReclamoDeRetencionRepositorio reclamos;
    private final CU13PagarAlAliado pago;
    private final CuentaBilleteraRepositorio cuentas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU13ReclamoDeCompra(
            Datos datos,
            ReclamoDeRetencionRepositorio reclamos,
            CU13PagarAlAliado pago,
            CuentaBilleteraRepositorio cuentas,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.pago = pago;
        this.cuentas = cuentas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    public enum AFavorDe {
        NEGOCIO,
        CLIENTE
    }

    @Transactional
    public SalidaReclamo congelar(UUID retencionId, UUID reclamoId, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_PUBLICIDAD, CodigoError.de(13, 9));
        return datos.conContexto(comoOperacion(llamador), dsl -> {
            pago.deCompra(dsl, retencionId);
            if (reclamos.usadoEnOtra(dsl, reclamoId, retencionId)) {
                throw deOtro();
            }
            if (!reclamos.congelar(dsl, retencionId, reclamoId, ahora())) {
                Reclamo actual = reclamos.ver(dsl, retencionId);
                if ("VIGENTE".equals(actual.estado()) && actual.reclamoId().isPresent()) {
                    throw deOtro();
                }
                throw cerrada(actual, "Esa compra ya no admite un reclamo: vencio, se entrego o se cerro.");
            }
            return salida(retencionId, reclamos.ver(dsl, retencionId));
        });
    }

    /** Repetir la misma decision devuelve lo mismo; la contraria se rechaza. */
    @Transactional
    public SalidaReclamo resolver(
            UUID retencionId, UUID reclamoId, AFavorDe aFavorDe, String claveIdempotencia, ContextoSesion llamador) {
        exigirServicio(llamador, SERVICIO_PUBLICIDAD, CodigoError.de(13, 9));
        ContextoSesion ctx = comoOperacion(llamador);
        return datos.conContexto(ctx, dsl -> {
            Retencion retencion = pago.deCompra(dsl, retencionId);
            Reclamo actual = reclamos.ver(dsl, retencionId);
            if (actual.reclamoId().filter(reclamoId::equals).isEmpty()) {
                throw deOtro();
            }
            if (actual.resueltoEn().isEmpty()) {
                if (aFavorDe == AFavorDe.NEGOCIO) {
                    pago.pagar(retencionId, claveIdempotencia, llamador);
                } else {
                    devolver(dsl, retencion, reclamoId, ctx);
                }
                actual = reclamos.ver(dsl, retencionId);
            }
            SalidaReclamo salida = salida(retencionId, actual);
            if (salida.aFavorDe() != aFavorDe) {
                throw cerrada(actual, "Ese reclamo ya se resolvio al reves: la plata se movio una sola vez.");
            }
            return salida;
        });
    }

    private void devolver(DSLContext dsl, Retencion retencion, UUID reclamoId, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        var liberadaPor = ReglasDeEjecucion.iniciador(ctx);
        // La cuenta antes que la retencion, como al pagar: cerrar la retencion recalcula el saldo de la cuenta. Al
        // reves, dos decisiones a la vez se esperan una a la otra y la base corta a cualquiera (AP-BD-05).
        ReglasDeEjecucion.bloquearEnOrden(dsl, cuentas, List.of(retencion.cuentaId()));
        if (!reclamos.liberarAlCliente(dsl, retencion.id(), reclamoId, liberadaPor, ahora)) {
            Reclamo actual = reclamos.ver(dsl, retencion.id());
            if (actual.resueltoEn().isPresent()) {
                return; // otra peticion resolvio primero: quien llama compara la decision
            }
            throw cerrada(actual, "El cliente ya confirmo la entrega de esa compra: solo se puede pagar al negocio.");
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.retencion_liberada",
                        "retencion_saldo",
                        retencion.id(),
                        CuerpoDelCierre.de(
                                retencion.id(),
                                retencion.cuentaId(),
                                retencion.monto().toString(),
                                RECLAMO_RESUELTO,
                                retencion.referenciaTipo(),
                                retencion.referenciaId(),
                                ahora),
                        UUID.fromString(ctx.traza().id())));
    }

    private static SalidaReclamo salida(UUID retencionId, Reclamo r) {
        AFavorDe decision =
                r.resueltoEn().isEmpty() ? null : "EJECUTADA".equals(r.estado()) ? AFavorDe.NEGOCIO : AFavorDe.CLIENTE;
        return new SalidaReclamo(
                retencionId,
                r.reclamoId().orElseThrow(),
                decision,
                r.resueltoEn().orElse(null));
    }

    private static ErrorDeNegocio deOtro() {
        return new ErrorDeNegocio(CodigoError.de(13, 14), "Ese reclamo no es el de esta compra.");
    }

    private static ErrorDeNegocio cerrada(Reclamo r, String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(13, 3), mensaje, Map.of("estado", r.estado()));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** {@code aFavorDe} y {@code resueltoEn} son nulos mientras el reclamo esta abierto. */
    public record SalidaReclamo(UUID retencionId, UUID reclamoId, AFavorDe aFavorDe, OffsetDateTime resueltoEn) {}
}
