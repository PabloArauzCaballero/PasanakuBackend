package bo.aportaya.notificaciones.infraestructura;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Que ya se aviso de un hecho, por la clave {@code <TIPO>:<agregado>:...} de sus notificaciones. */
@Repository
public class AvisosPreviosRepositorio {

    public boolean hayAlguno(DSLContext dsl, UUID agregado, List<String> tipos) {
        Condition alguno = tipos.stream()
                .map(tipo -> DSL.field("clave_deduplicacion", String.class).startsWith(tipo + ":" + agregado + ":"))
                .reduce(DSL.noCondition(), Condition::or);
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "notificacion")))
                .where(alguno));
    }

    /** Si se dejo esa marca en {@code evento_consumido}, sin mirar si hubo un aviso. */
    public boolean anotado(DSLContext dsl, UUID id, String marca) {
        return dsl.fetchExists(DSL.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "evento_consumido")))
                .where(DSL.field("id_evento", UUID.class).eq(id))
                .and(DSL.field("consumidor", String.class).eq(marca)));
    }

    /** El codigo de expediente que leyo la persona en el aviso de ese hecho que quedo en su bandeja; vacio si no hay. */
    public Optional<String> codigoAvisado(DSLContext dsl, UUID usuarioId, String prefijo) {
        return dsl.fetchOptional(
                        """
                        SELECT n.contexto->'variables'->>'codigo' FROM notificaciones.bandeja_entrada b
                          JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                         WHERE b.usuario_id = ? AND starts_with(n.clave_deduplicacion, ?)
                         ORDER BY n.creada_en DESC LIMIT 1
                        """,
                        usuarioId,
                        prefijo)
                .map(f -> f.get(0, String.class));
    }

    /**
     * Saca de la cola lo que todavia no salio por fuera de la app: por hecho, o de una persona. Lo que un lote ya reservo sigue su
     * camino, y lo guardado en la bandeja queda como historia. Devuelve cuantos avisos retiro.
     */
    public int retirarDeLaCola(
            DSLContext dsl, List<String> tipos, UUID agregado, UUID usuarioId, java.time.OffsetDateTime ahora) {
        String[] prefijos = tipos.stream()
                .map(t -> t + ":" + (agregado == null ? "" : agregado + ":"))
                .toArray(String[]::new);
        int sinEncolar = dsl.execute(
                """
                UPDATE notificaciones.notificacion n SET estado = 'CANCELADA', finalizada_en = ?::timestamptz
                 WHERE n.estado = 'CREADA' AND (?::uuid IS NULL OR n.usuario_id = ?::uuid)
                   AND EXISTS (SELECT 1 FROM unnest(?::text[]) p WHERE starts_with(n.clave_deduplicacion, p))""",
                ahora,
                usuarioId,
                usuarioId,
                prefijos);
        return sinEncolar
                + dsl.execute(
                        """
                        WITH fuera AS (
                          DELETE FROM notificaciones.cola_envio c
                           USING notificaciones.envio_notificacion e, notificaciones.notificacion n
                           WHERE e.id = c.envio_id AND n.id = e.notificacion_id AND e.canal <> 'IN_APP'
                             AND n.estado IN ('EN_COLA', 'PROGRAMADA')
                             AND (c.bloqueada_hasta IS NULL OR c.bloqueada_hasta < ?::timestamptz)
                             AND (?::uuid IS NULL OR n.usuario_id = ?::uuid)
                             AND EXISTS (SELECT 1 FROM unnest(?::text[]) p WHERE starts_with(n.clave_deduplicacion, p))
                          RETURNING e.id AS envio, n.id AS notificacion),
                        vencidos AS (
                          UPDATE notificaciones.envio_notificacion e SET estado = 'EXPIRADO' FROM fuera WHERE e.id = fuera.envio)
                        UPDATE notificaciones.notificacion n SET estado = 'CANCELADA', finalizada_en = ?::timestamptz
                          FROM fuera WHERE n.id = fuera.notificacion""",
                        ahora,
                        usuarioId,
                        usuarioId,
                        prefijos,
                        ahora);
    }
}
