package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Hasta donde puede entrar la persona, y si un aviso le llego por fuera de su bandeja.
 *
 * <p>El acceso se guarda en el canal {@code IN_APP} de esa persona ({@code canal_vinculado}): {@code NO_ALCANZABLE} mientras dura
 * la medida, y en {@code motivo_opt_out} cual es. Sin fila, entra a todo.
 */
@Component
public class BandejaAlAlcanceRepositorio {

    public AccesoDeLaCuenta accesoDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT motivo_opt_out FROM notificaciones.canal_vinculado
                         WHERE usuario_id = ? AND tipo = 'IN_APP' AND estado = 'NO_ALCANZABLE'
                        """,
                        usuarioId)
                .map(f -> AccesoDeLaCuenta.valueOf(f.get(0, String.class)))
                .orElse(AccesoDeLaCuenta.COMPLETO);
    }

    /** Desde cuando vale lo que se sabe del acceso de esa persona; vacio si nunca se supo de una medida. */
    public Optional<OffsetDateTime> accesoDesde(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        "SELECT verificado_en FROM notificaciones.canal_vinculado WHERE usuario_id = ? AND tipo = 'IN_APP'",
                        usuarioId)
                .map(f -> f.get(0, OffsetDateTime.class));
    }

    /** Gana lo mas nuevo: un evento que llega tarde no pisa a uno posterior. */
    public boolean anotar(DSLContext dsl, UUID usuarioId, AccesoDeLaCuenta acceso, OffsetDateTime desde) {
        boolean completo = acceso == AccesoDeLaCuenta.COMPLETO;
        return dsl.execute(
                        """
                        INSERT INTO notificaciones.canal_vinculado AS c
                            (id, usuario_id, tipo, identificador, verificado, verificado_en, rebotes_consecutivos, estado,
                             motivo_opt_out)
                        VALUES (gen_random_uuid(), ?, 'IN_APP', ?, true, ?::timestamptz, 0, ?, ?)
                        ON CONFLICT (tipo, identificador) DO UPDATE
                           SET estado = EXCLUDED.estado, motivo_opt_out = EXCLUDED.motivo_opt_out,
                               verificado_en = EXCLUDED.verificado_en
                         WHERE c.verificado_en IS NULL OR c.verificado_en < EXCLUDED.verificado_en
                        """,
                        usuarioId,
                        usuarioId.toString(),
                        desde,
                        completo ? "ACTIVO" : "NO_ALCANZABLE",
                        completo ? null : acceso.name())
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
