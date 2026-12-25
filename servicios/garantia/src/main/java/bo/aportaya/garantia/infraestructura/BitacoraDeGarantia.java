package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Quien hizo que sobre un reemplazo o una disolucion, en {@code comun.bitacora_evento} (append-only) y en la misma
 * transaccion que el cambio. Identificadores y un motivo fijo del caso de uso: nunca importes ni datos de personas.
 */
@Component
public class BitacoraDeGarantia {

    public void anotar(
            DSLContext dsl, UUID entidadId, String accion, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, valor_nuevo,
                     motivo, fecha_hora)
                VALUES (?::uuid, 'reemplazo_participante', ?::uuid, ?, ?::uuid, ?, 'PANEL_ADMIN', ?::uuid, '{}'::jsonb, ?,
                        ?::timestamptz)
                """,
                UUID.randomUUID(),
                entidadId,
                accion,
                ctx.usuarioId(),
                ctx.rol(),
                correlacion(ctx.traza().id()),
                motivo,
                ahora);
    }

    private static UUID correlacion(String traza) {
        try {
            return UUID.fromString(traza);
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(traza.getBytes(StandardCharsets.UTF_8));
        }
    }
}
