package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * El payload EXACTO de {@code contratos/pactos/notificaciones-garantia-aviso-guardado.json}, y que avisos la llevan. La del incidente
 * de seguridad la espera {@code cumplimiento} ({@code notificaciones-cumplimiento-aviso-guardado.json}): cada uno deja pasar la ajena.
 */
final class ConstanciaDeAviso {

    static final String EVENTO = "notificaciones.aviso_guardado";

    static final String INCIDENTE = "INCIDENTE_CON_TUS_DATOS";

    /** El aviso del catalogo y el nombre que espera quien pidio la constancia. */
    static final Map<String, String> POR_AVISO = Map.of(
            "DESCARGO_HABILITADO",
            "DESCARGO_HABILITADO",
            "DESCARGO_POR_VENCER",
            "DESCARGO_POR_VENCER",
            "DESCARGO_ACEPTADO",
            "DESCARGO_RESUELTO",
            "DESCARGO_RECHAZADO",
            "DESCARGO_RESUELTO",
            "EXPEDIENTE_FIRME",
            "EXPEDIENTE_FIRME",
            "APELACION_ACEPTADA",
            "APELACION_RESUELTA",
            "APELACION_RECHAZADA",
            "APELACION_RESUELTA",
            "RESTITUCION_HABILITADA",
            "RESTITUCION_HABILITADA",
            "RESTITUCION_DE_NEGOCIO_HABILITADA",
            "RESTITUCION_DE_NEGOCIO_HABILITADA",
            INCIDENTE,
            INCIDENTE);

    private ConstanciaDeAviso() {}

    static EventoDominio de(
            String tipo, UUID expedienteId, UUID usuarioId, Instant guardadoEn, Instant limite, UUID correlacion) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("tipo", tipo);
        carga.put("referenciaId", expedienteId.toString());
        carga.put("usuarioId", usuarioId.toString());
        carga.put("guardadoEn", guardadoEn.toString());
        if (limite != null) {
            carga.put("fechaLimite", limite.toString());
        }
        return new EventoDominio(EVENTO, "aviso", expedienteId, carga, correlacion);
    }
}
