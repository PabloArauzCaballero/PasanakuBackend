package bo.aportaya.identidad.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** The audit payload for account registration, credential rotation and revocation. Never includes the credential. */
final class EventoDeCuentaDeServicio {
    private EventoDeCuentaDeServicio() {}

    static EventoDominio crear(
            String tipo,
            UUID agregado,
            ContextoSesion ctx,
            String motivo,
            Map<String, Object> detalle,
            OffsetDateTime ahora) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("version", "1");
        carga.put("actorId", ctx.usuarioId().toString());
        carga.put("actorRol", ctx.rol());
        carga.put("origen", "PANEL_ADMIN");
        carga.put("motivo", motivo);
        carga.put("ocurridoEn", ahora.toString());
        carga.putAll(detalle);
        return new EventoDominio(
                tipo,
                "cuenta_servicio",
                agregado,
                carga,
                UUID.fromString(ctx.traza().id()));
    }
}
