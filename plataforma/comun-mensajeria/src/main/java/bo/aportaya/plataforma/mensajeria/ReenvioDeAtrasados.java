package bo.aportaya.plataforma.mensajeria;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Vuelve a mandar hechos que YA se publicaron y que Kafka ya no guarda, leyendolos de la bandeja de salida: para cuando el
 * oyente que los asienta estuvo apagado mas tiempo que la retencion.
 *
 * <p>Van a un tema propio, {@code <tema original>}{@value #SUFIJO}, que solo lee quien los asienta: en el comun, los demas
 * oyentes que nunca los atendieron los tomarian por nuevos y saldrian avisos viejos a la gente. Llevan el mismo
 * {@code event_id} y las mismas cabeceras, asi que repetir la corrida no repite el efecto.
 *
 * <p>No toca {@code evento_dominio}. Cada corrida deja su fila en {@code corrida_de_atrasados}: quien, por que, cuantos y
 * hasta donde llego. Una que se corto se sigue desde ahi.
 */
public class ReenvioDeAtrasados {

    public static final String SUFIJO = ".atrasados";

    private static final Logger BITACORA = LoggerFactory.getLogger(ReenvioDeAtrasados.class);
    private static final int POR_PAGINA = 500;
    private static final int LARGO_MINIMO_DEL_MOTIVO = 10;

    private final String esquema;
    private final DSLContext dsl;
    private final KafkaTemplate<String, String> kafka;
    private final Set<String> permitidos;
    private final Duration esperaPorEnvio;
    private final Table<Record> eventos;
    private final Table<Record> corridas;

    /** @param permitidos los tipos que tienen quien los lea en su tema de atrasados; otro se perderia sin aviso. */
    public ReenvioDeAtrasados(
            String esquema,
            DSLContext dsl,
            KafkaTemplate<String, String> kafka,
            Set<String> permitidos,
            Duration esperaPorEnvio) {
        this.esquema = Objects.requireNonNull(esquema, "esquema");
        this.dsl = Objects.requireNonNull(dsl, "dsl");
        this.kafka = Objects.requireNonNull(kafka, "kafka");
        this.permitidos = Set.copyOf(permitidos);
        this.esperaPorEnvio = Objects.requireNonNull(esperaPorEnvio, "esperaPorEnvio");
        this.eventos = DSL.table(DSL.name(esquema, "evento_dominio"));
        this.corridas = DSL.table(DSL.name(esquema, "corrida_de_atrasados"));
    }

    /** Que se reenvia: esos tipos, ocurridos desde {@code desde} (incluido) hasta {@code hasta} (sin incluirlo). */
    public record Pedido(Set<String> tipos, OffsetDateTime desde, OffsetDateTime hasta) {
        public Pedido {
            tipos = Set.copyOf(tipos);
        }

        private String tiposEnOrden() {
            return String.join(",", new TreeSet<>(tipos));
        }
    }

    /** @param faltaDesdeElCorte cuantos quedan de una corrida igual que se corto; vacio si no hay ninguna. */
    public record Conteo(Map<String, Integer> porTipo, int total, Optional<Integer> faltaDesdeElCorte) {}

    public record Resultado(UUID corrida, int publicados, boolean terminada) {}

    /** No se puede hacer lo pedido; el mensaje dice por que y no lleva datos de personas. */
    public static class NoSePuede extends RuntimeException {
        private static final long serialVersionUID = 1L;

        NoSePuede(String motivo) {
            super(motivo);
        }
    }

    /** No escribe ni publica nada. */
    public Conteo contar(Pedido pedido) {
        exigirPedido(pedido);
        Map<String, Integer> porTipo = new TreeMap<>();
        pedido.tipos().forEach(t -> porTipo.put(t, 0));
        dsl.select(DSL.field("tipo", String.class), DSL.count())
                .from(eventos)
                .where(delPedido(pedido))
                .groupBy(DSL.field("tipo"))
                .forEach(f -> porTipo.put(f.value1(), f.value2()));
        int total = porTipo.values().stream().mapToInt(Integer::intValue).sum();
        return new Conteo(porTipo, total, cortada(pedido).map(c -> dsl.fetchCount(eventos, faltantes(pedido, c))));
    }

    /**
     * Publica en orden de ocurrencia. Si un envio falla se corta ahi, sin saltearlo: detras puede venir la reversa de ese
     * mismo hecho. Volver a pedir lo mismo sigue desde el corte.
     *
     * @param confirmados el total que mostro {@link #contar}; si ya no es ese, no publica nada.
     */
    public Resultado publicar(Pedido pedido, int confirmados, String persona, String motivo) {
        String quien = exigir(persona, 1, "falta quien lo hace");
        String porque = exigir(motivo, LARGO_MINIMO_DEL_MOTIVO, "falta el motivo (al menos 10 letras)");
        int total = contar(pedido).total();
        if (total != confirmados) {
            throw new NoSePuede("se confirmaron %d y hoy son %d: volve a contar".formatted(confirmados, total));
        }
        if (total == 0) {
            throw new NoSePuede("no hay ninguno para reenviar");
        }
        Optional<Corte> corte = cortada(pedido);
        UUID corrida = abrir(pedido, total, quien, porque, corte);
        return recorrer(pedido, corrida, corte);
    }

    private Resultado recorrer(Pedido pedido, UUID corrida, Optional<Corte> desdeElCorte) {
        Optional<Corte> ultimo = desdeElCorte;
        int publicados = 0;
        while (true) {
            var pagina = dsl.select()
                    .from(eventos)
                    .where(ultimo.map(c -> faltantes(pedido, c)).orElseGet(() -> delPedido(pedido)))
                    .orderBy(DSL.field("ocurrido_en"), DSL.field("id"))
                    .limit(POR_PAGINA)
                    .fetch();
            if (pagina.isEmpty()) {
                dsl.update(corridas)
                        .set(DSL.field("terminada_en", OffsetDateTime.class), ahora())
                        .where(DSL.field("id", UUID.class).eq(corrida))
                        .execute();
                return new Resultado(corrida, publicados, true);
            }
            for (Record evento : pagina) {
                if (!enviar(evento)) {
                    return new Resultado(corrida, publicados, false);
                }
                publicados++;
                ultimo = Optional.of(
                        new Corte(evento.get("ocurrido_en", OffsetDateTime.class), evento.get("id", UUID.class)));
                anotarAvance(corrida, publicados, ultimo.get());
            }
        }
    }

    private boolean enviar(Record evento) {
        String tema = "aportaya." + evento.get("tipo", String.class) + SUFIJO;
        try {
            kafka.send(EnvelopeDeEvento.construir(evento, esquema, tema))
                    .get(esperaPorEnvio.toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            BITACORA.error("atrasados: no se pudo publicar {} en {}, se corta aca", evento.get("id"), tema, e);
            return false;
        }
    }

    /** Hasta donde llego una corrida: el ultimo que Kafka confirmo. */
    private record Corte(OffsetDateTime ocurridoEn, UUID evento) {}

    /** La ultima corrida del mismo pedido, si no termino y alcanzo a publicar algo. */
    private Optional<Corte> cortada(Pedido pedido) {
        return dsl.select()
                .from(corridas)
                .where(DSL.field("tipos", String.class).eq(pedido.tiposEnOrden()))
                .and(DSL.field("desde", OffsetDateTime.class).eq(pedido.desde()))
                .and(DSL.field("hasta", OffsetDateTime.class).eq(pedido.hasta()))
                .orderBy(DSL.field("iniciada_en").desc(), DSL.field("id"))
                .limit(1)
                .fetchOptional()
                .filter(c -> c.get("terminada_en") == null && c.get("ultimo_evento") != null)
                .map(c -> new Corte(
                        c.get("ultimo_ocurrido_en", OffsetDateTime.class), c.get("ultimo_evento", UUID.class)));
    }

    /** Una fila por corrida, tambien la que sigue a otra: arranca con el corte de la anterior, por si se corta en seguida. */
    private UUID abrir(Pedido pedido, int total, String quien, String porque, Optional<Corte> corte) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(corridas)
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("persona", String.class), quien)
                .set(DSL.field("motivo", String.class), porque)
                .set(DSL.field("tipos", String.class), pedido.tiposEnOrden())
                .set(DSL.field("desde", OffsetDateTime.class), pedido.desde())
                .set(DSL.field("hasta", OffsetDateTime.class), pedido.hasta())
                .set(DSL.field("cantidad", Integer.class), total)
                .set(
                        DSL.field("ultimo_ocurrido_en", OffsetDateTime.class),
                        corte.map(Corte::ocurridoEn).orElse(null))
                .set(
                        DSL.field("ultimo_evento", UUID.class),
                        corte.map(Corte::evento).orElse(null))
                .set(
                        DSL.field("iniciada_en", OffsetDateTime.class),
                        DSL.field("clock_timestamp()", OffsetDateTime.class))
                .execute();
        return id;
    }

    private void anotarAvance(UUID corrida, int publicados, Corte ultimo) {
        dsl.update(corridas)
                .set(DSL.field("publicados", Integer.class), publicados)
                .set(DSL.field("ultimo_ocurrido_en", OffsetDateTime.class), ultimo.ocurridoEn())
                .set(DSL.field("ultimo_evento", UUID.class), ultimo.evento())
                .where(DSL.field("id", UUID.class).eq(corrida))
                .execute();
    }

    /** Solo lo PUBLICADO: lo que todavia no salio lo manda el relevo, por el camino de siempre. */
    private static Condition delPedido(Pedido pedido) {
        return DSL.field("estado", String.class)
                .eq("PUBLICADO")
                .and(DSL.field("tipo", String.class).in(pedido.tipos()))
                .and(DSL.field("ocurrido_en", OffsetDateTime.class).ge(pedido.desde()))
                .and(DSL.field("ocurrido_en", OffsetDateTime.class).lt(pedido.hasta()));
    }

    private static Condition faltantes(Pedido pedido, Corte corte) {
        return delPedido(pedido)
                .and(DSL.row(DSL.field("ocurrido_en", OffsetDateTime.class), DSL.field("id", UUID.class))
                        .gt(DSL.row(corte.ocurridoEn(), corte.evento())));
    }

    private void exigirPedido(Pedido pedido) {
        if (pedido.tipos().isEmpty() || !permitidos.containsAll(pedido.tipos())) {
            throw new NoSePuede(
                    "los tipos que se pueden reenviar desde " + esquema + " son " + new TreeSet<>(permitidos));
        }
        if (!pedido.desde().isBefore(pedido.hasta())) {
            throw new NoSePuede("el rango de fechas esta vacio o al reves");
        }
        if (pedido.hasta().isAfter(OffsetDateTime.now())) {
            throw new NoSePuede("el rango termina en el futuro: la cantidad cambiaria mientras se publica");
        }
    }

    private static String exigir(String valor, int minimo, String queFalta) {
        String limpio = valor == null ? "" : valor.strip();
        if (limpio.length() < minimo) {
            throw new NoSePuede(queFalta);
        }
        return limpio;
    }

    private static org.jooq.Field<OffsetDateTime> ahora() {
        return DSL.field("clock_timestamp()", OffsetDateTime.class);
    }
}
