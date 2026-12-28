package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.ExcepcionDeSegregacion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** {@code identidad.excepcion_segregacion}: nace pendiente y se resuelve una sola vez (la base lo exige). */
@Repository
public class ExcepcionesRepositorio {

    private static final String LEER =
            """
            SELECT e.*, r.codigo AS rol_codigo,
                   para.nombres || ' ' || para.apellidos AS usuario_nombre,
                   quien.nombres || ' ' || quien.apellidos AS pedida_por_nombre
              FROM identidad.excepcion_segregacion e
              JOIN identidad.rol r ON r.id = e.rol_id
              LEFT JOIN identidad.usuario para ON para.id = e.usuario_id
              LEFT JOIN identidad.usuario quien ON quien.id = e.pedida_por
            """;

    public UUID insertar(
            DSLContext dsl,
            UUID usuarioId,
            UUID rolId,
            String motivo,
            UUID pedidaPor,
            OffsetDateTime pedidaEn,
            OffsetDateTime venceEn) {
        return dsl.fetchOne(
                        """
                        INSERT INTO identidad.excepcion_segregacion
                            (usuario_id, rol_id, motivo, estado, pedida_por, pedida_en, vence_en)
                        VALUES (?, ?, ?, 'PENDIENTE', ?, ?::timestamptz, ?::timestamptz)
                        RETURNING id
                        """,
                        usuarioId,
                        rolId,
                        motivo,
                        pedidaPor,
                        pedidaEn,
                        venceEn)
                .get(0, UUID.class);
    }

    public Optional<ExcepcionDeSegregacion> una(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(LEER + " WHERE e.id = ?", id).map(ExcepcionesRepositorio::leer);
    }

    public Optional<ExcepcionDeSegregacion> pendiente(DSLContext dsl, UUID usuarioId, UUID rolId) {
        return dsl.fetchOptional(
                        LEER + " WHERE e.usuario_id = ? AND e.rol_id = ? AND e.estado = 'PENDIENTE'", usuarioId, rolId)
                .map(ExcepcionesRepositorio::leer);
    }

    /** Las que esperan y las aprobadas que siguen vigentes, la que antes vence primero. */
    public List<ExcepcionDeSegregacion> abiertas(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.fetch(
                        LEER + " WHERE e.estado IN ('PENDIENTE', 'APROBADA') AND e.vence_en > ?::timestamptz"
                                + " ORDER BY e.vence_en, e.id LIMIT 100",
                        ahora)
                .map(ExcepcionesRepositorio::leer);
    }

    /** Una sola vez: la condicion va en la escritura. */
    public boolean resolver(DSLContext dsl, UUID id, String estado, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE identidad.excepcion_segregacion
                           SET estado = ?, resuelta_por = ?, resuelta_en = ?::timestamptz, motivo_resolucion = ?
                         WHERE id = ? AND estado = 'PENDIENTE'
                        """,
                        estado,
                        quien,
                        ahora,
                        motivo,
                        id)
                == 1;
    }

    /** Un pedido que nadie resolvio a tiempo deja su lugar al nuevo. */
    public void vencer(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.excepcion_segregacion SET estado = 'VENCIDA', resuelta_en = ?::timestamptz
                 WHERE id = ? AND estado = 'PENDIENTE'
                """,
                ahora,
                id);
    }

    public boolean cubre(DSLContext dsl, UUID usuarioId, UUID rolId, OffsetDateTime hasta, OffsetDateTime ahora) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.excepcion_segregacion")
                .where(
                        """
                        usuario_id = ? AND rol_id = ? AND estado = 'APROBADA' AND vence_en > ?::timestamptz
                        AND vence_en >= ?::timestamptz
                        """,
                        usuarioId,
                        rolId,
                        ahora,
                        hasta));
    }

    private static ExcepcionDeSegregacion leer(Record f) {
        return new ExcepcionDeSegregacion(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("rol_id", UUID.class),
                f.get("rol_codigo", String.class),
                Optional.ofNullable(f.get("usuario_nombre", String.class)),
                Optional.ofNullable(f.get("pedida_por_nombre", String.class)),
                f.get("motivo", String.class),
                f.get("estado", String.class),
                f.get("pedida_por", UUID.class),
                f.get("pedida_en", OffsetDateTime.class),
                f.get("vence_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("resuelta_por", UUID.class)),
                Optional.ofNullable(f.get("resuelta_en", OffsetDateTime.class)));
    }
}
