package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que {@code garantia} publica de un expediente ({@code contratos/pactos/garantia-notificaciones-*.json}). Todos dicen de
 * quien es ({@code usuarioId}) y cual es ({@code expedienteId}): sin eso la persona no se entera de que tiene un plazo.
 *
 * <p>El plazo viaja en dias habiles y no como fecha, porque corre desde que el aviso quedo guardado y eso se sabe despues.
 */
final class EventosDelExpediente {

    private EventosDelExpediente() {}

    /** Lo que se le imputa, para que se entere y corra su plazo. Se repite si no consta que se haya enterado. */
    static EventoDominio declarado(Expediente e, int diasDeDescargo, ContextoSesion ctx) {
        return new EventoDominio(
                "garantia.incumplimiento_declarado",
                "registro_incumplimiento",
                e.id(),
                Map.ofEntries(
                        Map.entry("expedienteId", e.id().toString()),
                        Map.entry("codigoExpediente", e.codigoExpediente()),
                        Map.entry("usuarioId", e.usuarioId().toString()),
                        Map.entry("grupoId", e.grupoId().toString()),
                        Map.entry("tipo", e.tipo()),
                        Map.entry("severidad", e.severidad()),
                        Map.entry("monto", e.montoInvolucrado().toString()),
                        Map.entry("moneda", e.montoInvolucrado().moneda().name()),
                        Map.entry(
                                "puedeDescargarHasta",
                                e.fechaLimiteSubsanacion().toString()),
                        Map.entry("diasHabilesDeDescargo", Integer.toString(diasDeDescargo)),
                        Map.entry("reincidencia", Integer.toString(e.numeroReincidencia()))),
                correlacion(ctx));
    }

    static EventoDominio descargoResuelto(
            UUID descargoId, Expediente e, boolean aceptado, String estado, int diasDeApelacion, ContextoSesion ctx) {
        return new EventoDominio(
                "garantia.descargo_resuelto",
                "descargo_participante",
                descargoId,
                Map.of(
                        "expedienteId", e.id().toString(),
                        "codigoExpediente", e.codigoExpediente(),
                        "usuarioId", e.usuarioId().toString(),
                        "aceptado", Boolean.toString(aceptado),
                        "estadoDelExpediente", estado,
                        "diasHabilesDeApelacion", Integer.toString(diasDeApelacion)),
                correlacion(ctx));
    }

    static EventoDominio apelacionResuelta(
            UUID apelacionId, Expediente e, boolean aceptada, String estado, ContextoSesion ctx) {
        return new EventoDominio(
                "garantia.apelacion_resuelta",
                "apelacion_sancion",
                apelacionId,
                Map.of(
                        "expedienteId", e.id().toString(),
                        "codigoExpediente", e.codigoExpediente(),
                        "usuarioId", e.usuarioId().toString(),
                        "aceptada", Boolean.toString(aceptada),
                        "estadoDelExpediente", estado),
                correlacion(ctx));
    }

    static EventoDominio porVencer(Expediente e, OffsetDateTime limite, ContextoSesion ctx) {
        return new EventoDominio(
                "garantia.descargo_por_vencer",
                "registro_incumplimiento",
                e.id(),
                Map.of(
                        "expedienteId", e.id().toString(),
                        "codigoExpediente", e.codigoExpediente(),
                        "usuarioId", e.usuarioId().toString(),
                        "fechaLimite", limite.toInstant().toString()),
                correlacion(ctx));
    }

    static EventoDominio firme(Expediente e, OffsetDateTime limite, ContextoSesion ctx) {
        return new EventoDominio(
                "garantia.expediente_firme",
                "registro_incumplimiento",
                e.id(),
                Map.of(
                        "expedienteId", e.id().toString(),
                        "codigoExpediente", e.codigoExpediente(),
                        "usuarioId", e.usuarioId().toString(),
                        // El plazo que se cumplio: distingue un aviso de otro si el plazo empezo de nuevo.
                        "fechaLimite", limite.toInstant().toString()),
                correlacion(ctx));
    }

    /**
     * El mismo hecho, porque la persona recupero el acceso a su cuenta (R-GAR-22). {@code notificaciones} tiene que avisar
     * siempre, con fecha nueva: la que mostro antes ya no vale. {@code accesoDesde} es el instante del cambio de identidad que lo devolvio.
     */
    static EventoDominio porAccesoRecuperado(EventoDominio e, OffsetDateTime recuperadoEn) {
        Map<String, Object> carga = new HashMap<>(e.carga());
        carga.put("motivoDelAviso", "ACCESO_RECUPERADO");
        carga.put("accesoDesde", recuperadoEn.toInstant().toString());
        return new EventoDominio(e.tipo(), e.agregado(), e.agregadoId(), carga, e.correlationId());
    }

    private static UUID correlacion(ContextoSesion ctx) {
        return UUID.fromString(ctx.traza().id());
    }
}
