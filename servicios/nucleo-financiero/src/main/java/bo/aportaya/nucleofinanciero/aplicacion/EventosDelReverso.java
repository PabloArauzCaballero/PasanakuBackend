package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio.Solicitud;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Los eventos de dominio que emite CU-14 al resolver un reverso. Solo arma la carga: quien los emite por outbox, y en
 * que transaccion, sigue siendo {@link CU14ReversarTransaccion}.
 */
final class EventosDelReverso {

    private EventosDelReverso() {}

    /** AP-CU14-03: el espejo dejaria una cuenta en negativo y queda una obligacion de restitucion. */
    static EventoDominio restitucionRequerida(
            ReversoRepositorio.Original original, Solicitud solicitud, UUID reversoId, ContextoSesion ctx) {
        return new EventoDominio(
                "nucleo_financiero.restitucion_requerida",
                "reverso_transaccion",
                reversoId,
                Map.of(
                        "transaccionOriginalId", original.id().toString(),
                        "monto", original.montoTotal().toString(),
                        "motivo", solicitud.motivo()),
                UUID.fromString(ctx.traza().id()));
    }

    /**
     * B-47 / R5-17: el reverso cambia TRES fuentes (billetera, mayor y, si era un aporte, la obligacion de aportes).
     * Las dos primeras se escriben en la transaccion de CU-14. La tercera es de aportes (98.1): este evento, por outbox
     * y en la misma transaccion, le lleva lo que necesita para converger sin leer esta base (el origen de la original,
     * que para un aporte es la obligacion, el importe y su moneda, y el contra-asiento). Campos ADITIVOS: el pacto con
     * garantia exige solo transaccionOriginalId y transaccionReversoId. Que hace aportes con una cuota pagada y
     * revertida es una decision de negocio pendiente (DECISION_REQUIRED, REPORTE de EJEC-7 H5).
     */
    static EventoDominio transaccionReversada(
            ReversoRepositorio.Original original,
            Solicitud solicitud,
            UUID transaccionReverso,
            UUID reversoId,
            Optional<UUID> contraAsiento,
            ContextoSesion ctx) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("transaccionOriginalId", original.id().toString());
        carga.put("transaccionReversoId", transaccionReverso.toString());
        carga.put("tipo", solicitud.tipo());
        carga.put("origenTipo", original.origenTipo());
        carga.put("origenId", original.origenId().toString());
        carga.put("monto", original.montoTotal().monto().setScale(2).toPlainString());
        carga.put("moneda", original.montoTotal().moneda().name());
        // Cual de los pagos de la cuota se devolvio: puede haber dos del mismo importe.
        original.pagoId().ifPresent(id -> carga.put("pagoId", id.toString()));
        contraAsiento.ifPresent(id -> carga.put("asientoContraId", id.toString()));
        // Quien lo pidio y quien lo autorizo, solo identificadores: dos personas distintas (AP-CU14-02).
        carga.put("solicitadaPor", solicitud.solicitadaPor().toString());
        carga.put("autorizadaPor", ctx.usuarioId().toString());
        return new EventoDominio(
                "nucleo_financiero.transaccion_reversada",
                "reverso_transaccion",
                reversoId,
                carga,
                UUID.fromString(ctx.traza().id()));
    }
}
