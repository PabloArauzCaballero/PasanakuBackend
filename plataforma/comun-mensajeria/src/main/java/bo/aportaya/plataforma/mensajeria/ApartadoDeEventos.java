package bo.aportaya.plataforma.mensajeria;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;

/**
 * 166 · la salida para un aviso que no se puede publicar nunca: mientras no sale, retiene los posteriores de su caso.
 *
 * <p>Apartarlo suelta a esos posteriores, asi que nunca es automatico: una persona lo propone con un motivo y OTRA lo
 * confirma (la tabla lo exige). No borra nada: el aviso queda {@code APARTADO}, y {@link #volver} lo devuelve a la
 * espera con su fecha de siempre, para que salga antes que los de su caso que sigan sin salir.
 */
public class ApartadoDeEventos {

    private static final int LARGO_MINIMO_DEL_MOTIVO = 10;

    private final String esquema;
    private final DSLContext dsl;
    private final Table<Record> eventos;
    private final Table<Record> apartados;

    public ApartadoDeEventos(String esquema, DSLContext dsl) {
        this.esquema = Objects.requireNonNull(esquema, "esquema");
        this.dsl = Objects.requireNonNull(dsl, "dsl");
        this.eventos = DSL.table(DSL.name(esquema, "evento_dominio"));
        this.apartados = DSL.table(DSL.name(esquema, "evento_apartado"));
    }

    /** Un aviso, sin su contenido: el contenido puede tener datos de personas. */
    public record Aviso(UUID id, String tipo, String estado, OffsetDateTime ocurridoEn) {}

    /** El aviso y los posteriores de su caso: {@code sueltos} todavia no salieron, {@code yaSalieron} es cuantos si. */
    public record Situacion(Aviso aviso, List<Aviso> sueltos, int yaSalieron) {}

    /** No se puede hacer lo pedido; el mensaje dice por que y no lleva datos de personas. */
    public static class NoSePuede extends RuntimeException {
        private static final long serialVersionUID = 1L;

        NoSePuede(String motivo) {
            super(motivo);
        }
    }

    public Situacion ver(UUID evento) {
        return situacion(dsl, evento);
    }

    /** Primer paso: no cambia nada del aviso. */
    public Situacion proponer(UUID evento, String persona, String motivo) {
        String quien = exigirPersona(persona);
        String porque = exigirMotivo(motivo);
        return enTurno(tx -> {
            var antes = situacion(tx, evento);
            exigirQueNoEsteSaliendo(tx, evento);
            int nuevas = tx.insertInto(apartados)
                    .columns(DSL.field("evento_id"), DSL.field("motivo"), DSL.field("propuesto_por"))
                    .values(evento, porque, quien)
                    .onConflictDoNothing()
                    .execute();
            if (nuevas == 0) {
                throw new NoSePuede("ya hay una propuesta abierta para ese aviso");
            }
            return antes;
        });
    }

    /** Segundo paso, de otra persona: recien aca el aviso queda apartado y su caso sigue. */
    public Situacion confirmar(UUID evento, String persona) {
        String quien = exigirPersona(persona);
        return enTurno(tx -> {
            String propuso = tx.select(DSL.field("propuesto_por", String.class))
                    .from(apartados)
                    .where(DSL.field("evento_id", UUID.class).eq(evento))
                    .and("vuelto_en IS NULL AND confirmado_en IS NULL")
                    .fetchOne(0, String.class);
            if (propuso == null) {
                throw new NoSePuede("no hay una propuesta por confirmar para ese aviso");
            }
            if (propuso.equals(quien)) {
                throw new NoSePuede("confirma otra persona, no la que lo propuso");
            }
            exigirQueNoEsteSaliendo(tx, evento);
            tx.update(apartados)
                    .set(DSL.field("confirmado_por", String.class), quien)
                    .set(DSL.field("confirmado_en", OffsetDateTime.class), ahora())
                    .where(DSL.field("evento_id", UUID.class).eq(evento))
                    .and("vuelto_en IS NULL")
                    .execute();
            tx.update(eventos)
                    .set(DSL.field("estado", String.class), "APARTADO")
                    .set(DSL.field("proximo_intento_en", OffsetDateTime.class), (OffsetDateTime) null)
                    .where(DSL.field("id", UUID.class).eq(evento))
                    .execute();
            return situacion(tx, evento);
        });
    }

    /** Deshace: el aviso vuelve a la espera con su fecha original. Si solo estaba propuesto, cierra la propuesta. */
    public Situacion volver(UUID evento, String persona, String motivo) {
        String quien = exigirPersona(persona);
        String porque = exigirMotivo(motivo);
        return enTurno(tx -> {
            int cerradas = tx.update(apartados)
                    .set(DSL.field("vuelto_por", String.class), quien)
                    .set(DSL.field("vuelto_en", OffsetDateTime.class), ahora())
                    .set(DSL.field("motivo_vuelta", String.class), porque)
                    .where(DSL.field("evento_id", UUID.class).eq(evento))
                    .and("vuelto_en IS NULL")
                    .execute();
            if (cerradas == 0) {
                throw new NoSePuede("ese aviso no esta apartado ni propuesto");
            }
            tx.update(eventos)
                    .set(DSL.field("estado", String.class), "PENDIENTE")
                    .set(DSL.field("intentos", Short.class), (short) 0)
                    .set(DSL.field("proximo_intento_en", OffsetDateTime.class), (OffsetDateTime) null)
                    .where(DSL.field("id", UUID.class).eq(evento))
                    .and("estado = 'APARTADO'")
                    .execute();
            return situacion(tx, evento);
        });
    }

    /** El mismo turno que toma el relevo: nadie toma una tanda mientras se decide. */
    private Situacion enTurno(java.util.function.Function<DSLContext, Situacion> paso) {
        return dsl.transactionResult(cfg -> {
            TandaDelOutbox.turno(cfg.dsl(), esquema);
            return paso.apply(cfg.dsl());
        });
    }

    /** Solo se aparta lo que ya fallo y no esta saliendo ahora: uno que nunca se intento no esta trabado. */
    private void exigirQueNoEsteSaliendo(DSLContext tx, UUID evento) {
        boolean trabado = tx.fetchExists(tx.selectOne()
                .from(eventos)
                .where(DSL.field("id", UUID.class).eq(evento))
                .and("estado IN ('PENDIENTE', 'FALLIDO') AND ultimo_error IS NOT NULL")
                .forUpdate());
        if (!trabado) {
            throw new NoSePuede("ese aviso no esta trabado: no fallo nunca, ya salio, ya esta apartado o esta saliendo"
                    + " en este momento");
        }
    }

    private Situacion situacion(DSLContext tx, UUID evento) {
        Record fila = tx.select()
                .from(eventos)
                .where(DSL.field("id", UUID.class).eq(evento))
                .fetchOne();
        if (fila == null) {
            throw new NoSePuede("no existe ese aviso en " + esquema);
        }
        var posteriores = DSL.field("agregado_id", UUID.class)
                .eq(fila.get("agregado_id", UUID.class))
                .and(DSL.row(DSL.field("ocurrido_en", OffsetDateTime.class), DSL.field("id", UUID.class))
                        .gt(DSL.row(fila.get("ocurrido_en", OffsetDateTime.class), evento)));
        var sueltos = tx.select()
                .from(eventos)
                .where(posteriores)
                .and("estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO')")
                .orderBy(DSL.field("ocurrido_en"), DSL.field("id"))
                .fetch(ApartadoDeEventos::aviso);
        int yaSalieron = tx.fetchCount(eventos, posteriores.and("estado = 'PUBLICADO'"));
        return new Situacion(aviso(fila), sueltos, yaSalieron);
    }

    private static Aviso aviso(Record fila) {
        return new Aviso(
                fila.get("id", UUID.class),
                fila.get("tipo", String.class),
                fila.get("estado", String.class),
                fila.get("ocurrido_en", OffsetDateTime.class));
    }

    private static org.jooq.Field<OffsetDateTime> ahora() {
        return DSL.field("now()", OffsetDateTime.class);
    }

    /** Sin distinguir mayusculas ni espacios: «Ana» y «ana » son la misma persona. */
    private static String exigirPersona(String persona) {
        String limpia = persona == null ? "" : persona.strip().toLowerCase(Locale.ROOT);
        if (limpia.isEmpty()) {
            throw new NoSePuede("falta quien lo hace");
        }
        return limpia;
    }

    private static String exigirMotivo(String motivo) {
        String limpio = motivo == null ? "" : motivo.strip();
        if (limpio.length() < LARGO_MINIMO_DEL_MOTIVO) {
            throw new NoSePuede("falta el motivo (al menos " + LARGO_MINIMO_DEL_MOTIVO + " letras)");
        }
        return limpio;
    }
}
