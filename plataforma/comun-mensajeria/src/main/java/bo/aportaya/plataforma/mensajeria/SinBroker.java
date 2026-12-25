package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;

/** N1 · lo que el {@link Relevo} hace con el outbox cuando el broker no esta: devolver y medir, sin contar intentos. */
final class SinBroker {

    private SinBroker() {}

    /** El broker se cayo a mitad de la tanda: lo no publicado vuelve a PENDIENTE. */
    static void devolver(DSLContext dsl, String esquema, List<Record> sinPublicar) {
        dsl.update(DSL.table(DSL.name(esquema, "evento_dominio")))
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .where(DSL.field("id")
                        .in(sinPublicar.stream().map(r -> r.get("id")).toList()))
                .execute();
    }

    /** Segundos del PENDIENTE mas viejo: sin esto la metrica de atraso marcaria 0 justo durante el corte. */
    static long edadDeLoPendiente(DSLContext dsl, String esquema) {
        OffsetDateTime masViejo = dsl.select(DSL.min(DSL.field("ocurrido_en", OffsetDateTime.class)))
                .from(DSL.table(DSL.name(esquema, "evento_dominio")))
                .where(DSL.field("estado").eq("PENDIENTE"))
                .fetchOne(0, OffsetDateTime.class);
        return masViejo == null
                ? 0
                : Duration.between(masViejo.toInstant(), Instant.now()).toSeconds();
    }
}
