package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;

/**
 * Que eventos toma el {@link Relevo} en cada vuelta: los mas viejos que ya se pueden intentar, y ninguno que tenga por
 * delante otro del MISMO caso ({@code agregado_id}) que todavia no salio y ahora no se puede intentar.
 *
 * <p>Sin eso, un «se inicio» que fallaba y esperaba su reintento salia despues del «se aprobo» del mismo caso. Frenan
 * PENDIENTE en espera, TOMADO por otro relevo y FALLIDO; no frenan PUBLICADO ni APARTADO (lo aparto una persona).
 */
final class TandaDelOutbox {

    private static final int POR_TANDA = 100;

    private TandaDelOutbox() {}

    /**
     * Tx corta, sin tocar Kafka. Un {@code TOMADO} mas viejo que {@code huerfanoTras} es un huerfano — el relevo que lo
     * tomo murio sin marcar nada — y se retoma igual que un PENDIENTE (H2.S3).
     */
    static List<Record> tomar(DSLContext dsl, String esquema, String identidad, Duration huerfanoTras) {
        var tabla = DSL.table(DSL.name(esquema, "evento_dominio"));
        OffsetDateTime umbralHuerfano = OffsetDateTime.now().minus(huerfanoTras);
        return dsl.transactionResult(cfg -> {
            DSLContext tx = DSL.using(cfg);
            turno(tx, esquema);
            var subconsulta = tx.select(campo("e", "id", UUID.class))
                    .from(tabla.as("e"))
                    .where(sePuedeIntentar("e", umbralHuerfano))
                    .andNotExists(tx.selectOne()
                            .from(tabla.as("a"))
                            .where(campo("a", "agregado_id", UUID.class).eq(campo("e", "agregado_id", UUID.class)))
                            .and(sinSalir("a"))
                            .and(DSL.row(campo("a", "ocurrido_en", OffsetDateTime.class), campo("a", "id", UUID.class))
                                    .lt(DSL.row(
                                            campo("e", "ocurrido_en", OffsetDateTime.class),
                                            campo("e", "id", UUID.class))))
                            .andNot(sePuedeIntentar("a", umbralHuerfano)))
                    .orderBy(campo("e", "ocurrido_en", OffsetDateTime.class), campo("e", "id", UUID.class))
                    .limit(POR_TANDA)
                    .forUpdate();
            var tomados = tx.update(tabla)
                    .set(DSL.field("estado", String.class), "TOMADO")
                    .set(DSL.field("tomado_en", OffsetDateTime.class), DSL.field("now()", OffsetDateTime.class))
                    .set(DSL.field("tomado_por", String.class), identidad)
                    .where(DSL.field("id", UUID.class).in(subconsulta))
                    .returning(
                            DSL.field("id"),
                            DSL.field("tipo"),
                            DSL.field("agregado_id"),
                            DSL.field("payload"),
                            DSL.field("metadatos"),
                            DSL.field("correlation_id"),
                            DSL.field("causation_id"),
                            DSL.field("ocurrido_en"),
                            DSL.field("intentos"))
                    .fetch();
            // El orden de la subconsulta elige CUALES se toman; RETURNING los devuelve en cualquier orden.
            return tomados.stream()
                    .sorted(Comparator.comparing((Record fila) -> fila.get("ocurrido_en", OffsetDateTime.class)
                                    .toInstant())
                            .thenComparing(fila -> fila.get("id").toString()))
                    .toList();
        });
    }

    /**
     * De a uno por esquema, hasta el COMMIT: dos relevos (el cerrojo del planificador vence a los 30 s) o un apartado
     * que mirasen a la vez no verian lo que el otro esta tomando. Va en su propia sentencia para que la siguiente ya
     * vea lo que confirmo el anterior.
     */
    static void turno(DSLContext tx, String esquema) {
        tx.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "outbox:" + esquema);
    }

    /** Los estados van escritos en la consulta, no como parametros: asi el planificador reconoce los indices parciales. */
    static Condition sinSalir(String alias) {
        return campo(alias, "estado", String.class)
                .in(DSL.inline("PENDIENTE"), DSL.inline("TOMADO"), DSL.inline("FALLIDO"));
    }

    private static Condition sePuedeIntentar(String alias, OffsetDateTime umbralHuerfano) {
        Field<OffsetDateTime> proximo = campo(alias, "proximo_intento_en", OffsetDateTime.class);
        Field<OffsetDateTime> tomadoEn = campo(alias, "tomado_en", OffsetDateTime.class);
        return campo(alias, "estado", String.class)
                .eq(DSL.inline("PENDIENTE"))
                .and(proximo.isNull().or(proximo.le(DSL.field("now()", OffsetDateTime.class))))
                .or(campo(alias, "estado", String.class)
                        .eq(DSL.inline("TOMADO"))
                        .and(tomadoEn.isNotNull())
                        .and(tomadoEn.lt(umbralHuerfano)));
    }

    private static <T> Field<T> campo(String alias, String nombre, Class<T> tipo) {
        return DSL.field(DSL.name(alias, nombre), tipo);
    }
}
