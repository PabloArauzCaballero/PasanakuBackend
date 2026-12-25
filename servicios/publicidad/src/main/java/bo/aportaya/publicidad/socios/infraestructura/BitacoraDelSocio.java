package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Quien hizo que sobre los accesos y los paquetes de un negocio (E7, regla 96.8.3), en {@code comun.bitacora_evento}
 * (append-only, encadenada en la base) y en la MISMA transaccion del cambio. Solo identificadores y codigos: ni correos
 * ni nombres (regla 90.2.1).
 */
@Component
public class BitacoraDelSocio {

    private static final ObjectMapper JSON = new ObjectMapper();

    public void anotar(
            DSLContext dsl,
            String entidad,
            UUID entidadId,
            String accion,
            boolean operador,
            Map<String, Object> valor,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, valor_nuevo,
                     motivo, fecha_hora)
                VALUES (?::uuid, ?, ?::uuid, ?, ?::uuid, ?, ?, ?::uuid, ?::jsonb, ?, ?::timestamptz)
                """,
                UUID.randomUUID(),
                entidad,
                entidadId,
                accion,
                ctx.usuarioId(),
                ctx.rol(),
                operador ? "PANEL_ADMIN" : "APP_WEB",
                correlacion(ctx.traza().id()),
                json(valor),
                motivo,
                ahora);
    }

    private static String json(Map<String, Object> valor) {
        try {
            return JSON.writeValueAsString(valor);
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException("valor de bitacora ilegible", imposible);
        }
    }

    private static UUID correlacion(String traza) {
        try {
            return UUID.fromString(traza);
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(traza.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
