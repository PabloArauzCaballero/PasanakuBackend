package bo.aportaya.nucleofinanciero.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Que recarga se le pregunta ahora al banco. Una que ya se cobro y espera a Tesoreria no se vuelve a preguntar. */
@Component
public class RecargasPorPreguntarRepositorio {

    private static final org.jooq.Table<Record> ORDENES = DSL.table(DSL.name("nucleo_financiero", "orden_recarga"));
    private static final Condition SIN_COBRO_REGISTRADO = DSL.condition("NOT EXISTS (SELECT 1 FROM"
            + " nucleo_financiero.recarga_sin_acreditar s WHERE s.orden_recarga_id = orden_recarga.id)");

    /**
     * Reclama UNA orden pendiente y no vencida para consultarla al banco, con {@code FOR UPDATE SKIP LOCKED}: si otra
     * replica (o tesoreria, o {@code acreditar}) ya tiene la fila tomada, esta la salta en vez de esperar, y el mismo
     * pago no se consulta dos veces a la vez. El bloqueo dura lo que la transaccion de quien llama.
     *
     * @param excluidas ordenes que esta corrida ya vio o que estan en espera por un intento fallido
     */
    public Optional<UUID> reclamarPendiente(DSLContext dsl, OffsetDateTime ahora, Collection<UUID> excluidas) {
        var consulta = dsl.select(DSL.field("id", UUID.class))
                .from(ORDENES)
                .where(DSL.field("estado").eq("PENDIENTE"))
                .and(DSL.field("expira_en", OffsetDateTime.class)
                        .isNull()
                        .or(DSL.field("expira_en", OffsetDateTime.class).gt(ahora)))
                .and(SIN_COBRO_REGISTRADO);
        var filtrada = excluidas.isEmpty()
                ? consulta
                : consulta.and(DSL.field("id", UUID.class).notIn(excluidas));
        return Optional.ofNullable(filtrada.orderBy(DSL.field("solicitada_en"), DSL.field("id"))
                .limit(1)
                .forUpdate()
                .skipLocked()
                .fetchOne(DSL.field("id", UUID.class)));
    }

    /**
     * Toma UNA orden vencida y anota que se pregunta ahora. La anotacion es lo que reparte el trabajo: se confirma antes de
     * llamar al banco, asi ninguna conexion espera la respuesta y la misma orden no vuelve a salir hasta {@code antesDe}.
     *
     * @param desde las que vencieron antes de este instante ya no se preguntan
     * @param antesDe solo las que no se preguntaron desde este instante
     */
    public Optional<UUID> tomarVencida(
            DSLContext dsl, OffsetDateTime ahora, OffsetDateTime desde, OffsetDateTime antesDe) {
        return dsl.fetchOptional(
                        """
                        UPDATE nucleo_financiero.orden_recarga SET ultima_consulta_en = ?::timestamptz
                         WHERE id = (SELECT o.id FROM nucleo_financiero.orden_recarga o
                                      WHERE o.estado IN ('PENDIENTE', 'EXPIRADA')
                                        AND o.expira_en <= ?::timestamptz AND o.expira_en > ?::timestamptz
                                        AND (o.ultima_consulta_en IS NULL OR o.ultima_consulta_en <= ?::timestamptz)
                                        AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.recarga_sin_acreditar s
                                                         WHERE s.orden_recarga_id = o.id)
                                      ORDER BY o.ultima_consulta_en NULLS FIRST, o.expira_en, o.id
                                      LIMIT 1 FOR UPDATE SKIP LOCKED)
                        RETURNING id""",
                        ahora,
                        ahora,
                        desde,
                        antesDe)
                .map(f -> f.get("id", UUID.class));
    }

    /** Todavia puede llegar un pago de esa orden y nadie lo registro. {@code false} tambien si la orden no existe. */
    public boolean sigueEsperando(DSLContext dsl, UUID ordenId) {
        return dsl.fetchExists(DSL.selectOne()
                .from(ORDENES)
                .where(DSL.field("id", UUID.class).eq(ordenId))
                .and(DSL.field("estado", String.class).in("PENDIENTE", "EXPIRADA"))
                .and(SIN_COBRO_REGISTRADO));
    }
}
