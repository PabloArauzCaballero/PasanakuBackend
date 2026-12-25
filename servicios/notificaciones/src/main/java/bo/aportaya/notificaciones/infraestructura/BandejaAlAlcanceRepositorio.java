package bo.aportaya.notificaciones.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Si la persona puede abrir su bandeja, y si un aviso le llego por fuera de ella. Con la cuenta restringida la app no la deja
 * entrar al centro de avisos: guardarlo ahi no prueba que se entero.
 *
 * <p>Se guarda como el canal {@code IN_APP} de esa persona en {@code canal_vinculado}: {@code NO_ALCANZABLE} mientras dura la
 * restriccion. Sin fila, puede.
 */
@Component
public class BandejaAlAlcanceRepositorio {

    /**
     * LA condicion. Si algun dia la cuenta suspendida puede leer su bandeja (basta permitir la ruta en la sesion restringida),
     * se cambia solo aca: devolver siempre {@code true}.
     */
    public boolean puedeAbrirla(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT 1 FROM notificaciones.canal_vinculado
                         WHERE usuario_id = ? AND tipo = 'IN_APP' AND estado = 'NO_ALCANZABLE'
                        """,
                        usuarioId)
                .isEmpty();
    }

    /** Gana lo mas nuevo: un evento que llega tarde no pisa a uno posterior. */
    public boolean anotar(DSLContext dsl, UUID usuarioId, boolean restringida, OffsetDateTime desde) {
        return dsl.execute(
                        """
                        INSERT INTO notificaciones.canal_vinculado AS c
                            (id, usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado)
                        VALUES (gen_random_uuid(), ?, 'IN_APP', ?, true, ?::timestamptz, 0, ?)
                        ON CONFLICT (tipo, identificador) DO UPDATE
                           SET estado = EXCLUDED.estado, verificado_en = EXCLUDED.verificado_en
                         WHERE c.verificado_en IS NULL OR c.verificado_en < EXCLUDED.verificado_en
                        """,
                        usuarioId,
                        usuarioId.toString(),
                        desde,
                        restringida ? "NO_ALCANZABLE" : "ACTIVO")
                == 1;
    }

    /** Cuando el proveedor de correo o de push acepto por ultima vez un aviso de ese hecho. */
    public Optional<OffsetDateTime> recibidoPorFuera(DSLContext dsl, UUID usuarioId, String prefijo) {
        return dsl.fetchOptional(
                        """
                        SELECT e.enviado_en FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                         WHERE n.usuario_id = ? AND starts_with(n.clave_deduplicacion, ?)
                           AND e.canal <> 'IN_APP' AND e.enviado_en IS NOT NULL AND e.estado <> 'FALLIDO'
                         ORDER BY e.enviado_en DESC LIMIT 1
                        """,
                        usuarioId,
                        prefijo)
                .map(f -> f.get(0, OffsetDateTime.class));
    }

    /** El aviso que lleva un envio. */
    public Optional<AvisoEnviado> avisoDe(DSLContext dsl, UUID envioId) {
        return dsl.fetchOptional(
                        """
                        SELECT n.usuario_id, n.clave_deduplicacion, n.contexto->'variables'->>'dias_habiles', n.correlation_id
                          FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                         WHERE e.id = ?
                        """,
                        envioId)
                .map(f -> new AvisoEnviado(
                        f.get(0, UUID.class), f.get(1, String.class), f.get(2, String.class), f.get(3, UUID.class)));
    }

    /** @param diasHabiles el plazo que empieza con el aviso, o {@code null} si no tiene */
    public record AvisoEnviado(UUID usuarioId, String clave, String diasHabiles, UUID correlationId) {}
}
