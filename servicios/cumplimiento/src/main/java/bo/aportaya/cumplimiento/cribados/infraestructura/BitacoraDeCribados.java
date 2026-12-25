package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El rastro del cribado en {@code comun.bitacora_evento} (append-only, encadenada por hash en la base; R-AUD-02/03,
 * regla 90.2.7): QUIEN resolvio una coincidencia, con QUE fundamento, y QUIEN leyo un cribado. Patron nativo:
 * {@code aportes/.../AuditoriaRepositorio}. {@code hash_registro} y {@code hash_anterior} los calcula el disparador.
 *
 * <p>El fundamento va en {@code valor_nuevo} (JSONB; {@code motivo} es VARCHAR(300) y el contrato admite 1000). Esta
 * tabla no sale de la plataforma: el deber de reserva se cumple porque el fundamento no viaja en el evento ni en la
 * respuesta a publicidad. Un servicio (rol {@code SERVICIO_*}) no es una persona: queda su rol y {@code actor_usuario_id}
 * nulo (la columna tiene FK a {@code identidad.usuario}).
 */
@Component
public class BitacoraDeCribados {

    static final String ENTIDAD = "cribado_contraparte";

    /** R0-H1 · la resolucion del oficial, con su fundamento, en la misma transaccion del UPDATE. */
    public void resolucion(
            DSLContext dsl,
            UUID cribadoId,
            String decision,
            String fundamento,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id,
                     valor_anterior, valor_nuevo, motivo, fecha_hora)
                VALUES (?, ?, ?, 'CAMBIO_ESTADO', ?, ?, ?, ?,
                        jsonb_build_object('resultado', 'COINCIDENCIA_POTENCIAL'),
                        jsonb_build_object('resultado', ?::text, 'fundamento', ?::text),
                        'R-UIF-14: resolucion del oficial de cumplimiento', ?::timestamptz)
                """,
                UUID.randomUUID(),
                ENTIDAD,
                cribadoId,
                actor(ctx),
                ctx.rol(),
                origen(ctx),
                correlacion(ctx),
                decision,
                fundamento,
                ahora);
    }

    /** R-UIF-23 · cada vez que un descarte anterior se aplica a un cribado nuevo, y cual fue. Lo hace el sistema. */
    public void descarteAplicado(DSLContext dsl, UUID cribadoId, UUID decisionPrevia, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_rol, origen, correlation_id, valor_nuevo, motivo, fecha_hora)
                VALUES (?, ?, ?, 'CREACION', 'SISTEMA', 'TAREA_PROGRAMADA', ?,
                        jsonb_build_object('resultado', 'DESCARTE_VIGENTE', 'decision_previa_id', ?::text),
                        'R-UIF-23: rige el descarte anterior', ?::timestamptz)
                """,
                UUID.randomUUID(),
                ENTIDAD,
                cribadoId,
                UUID.randomUUID(),
                decisionPrevia.toString(),
                ahora);
    }

    /** R-UIF-25 · quien propuso y quien aprobo que el control empiece a frenar. No nombra a ninguna persona cribada. */
    public void control(DSLContext dsl, String paso, String fundamento, ContextoSesion ctx, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id,
                     valor_nuevo, motivo, fecha_hora)
                SELECT ?, 'control_de_personas', c.id, 'CAMBIO_CONFIGURACION', ?, ?, ?, ?,
                       jsonb_build_object('paso', ?::text, 'fundamento', ?::text), 'R-UIF-25: dos personas', ?::timestamptz
                  FROM cumplimiento.control_de_personas c
                """,
                UUID.randomUUID(),
                actor(ctx),
                ctx.rol(),
                origen(ctx),
                correlacion(ctx),
                paso,
                fundamento,
                ahora);
    }

    /** La segunda persona que libero las salidas, con su fundamento, en la misma transaccion. */
    public void liberacion(
            DSLContext dsl, UUID cribadoId, String fundamento, ContextoSesion ctx, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id,
                     valor_nuevo, motivo, fecha_hora)
                VALUES (?, 'freno_de_salidas', ?, 'CAMBIO_ESTADO', ?, ?, ?, ?,
                        jsonb_build_object('liberado', true, 'fundamento', ?::text),
                        'R-UIF-22: segunda persona de cumplimiento', ?::timestamptz)
                """,
                UUID.randomUUID(),
                cribadoId,
                actor(ctx),
                ctx.rol(),
                origen(ctx),
                correlacion(ctx),
                fundamento,
                ahora);
    }

    /** R0-H14 · toda lectura de un cribado deja rastro (regla 90.2.7: incluidas las lecturas). Sin el contenido. */
    public void lectura(DSLContext dsl, UUID cribadoId, ContextoSesion ctx, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id,
                     motivo, fecha_hora)
                VALUES (?, ?, ?, 'ACCESO_DATOS', ?, ?, ?, ?, 'consultarCribado', ?::timestamptz)
                """,
                UUID.randomUUID(),
                ENTIDAD,
                cribadoId,
                actor(ctx),
                ctx.rol(),
                origen(ctx),
                correlacion(ctx),
                ahora);
    }

    private static UUID actor(ContextoSesion ctx) {
        return esServicio(ctx) ? null : ctx.usuarioId();
    }

    /** El oficial trabaja desde el backoffice; un servicio llega por la API interna (catalogo de {@code origen}). */
    private static String origen(ContextoSesion ctx) {
        return esServicio(ctx) ? "API_PUBLICA" : "PANEL_ADMIN";
    }

    private static boolean esServicio(ContextoSesion ctx) {
        return ctx.rol() != null && ctx.rol().startsWith("SERVICIO_");
    }

    /** La traza del pedido; si no es un UUID, uno derivado estable (la columna es UUID NOT NULL). */
    public static UUID correlacion(ContextoSesion ctx) {
        try {
            return UUID.fromString(ctx.traza().id());
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(ctx.traza().id().getBytes(StandardCharsets.UTF_8));
        }
    }
}
