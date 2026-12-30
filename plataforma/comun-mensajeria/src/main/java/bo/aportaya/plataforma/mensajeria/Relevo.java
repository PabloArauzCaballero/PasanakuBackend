package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Lee el outbox y publica DESPUES del {@code COMMIT}. Es **al menos una vez**, y por
 * eso todo consumidor es idempotente.
 *
 * <p><b>Los de un mismo caso salen en orden</b> (166): si uno no sale, los posteriores
 * de su {@code agregado_id} esperan y los demas casos siguen. Que se toma en cada
 * vuelta, y por que dos replicas no se pisan, esta en {@link TandaDelOutbox}.
 *
 * <p><b>Tomar, publicar, marcar — tres pasos, dos transacciones cortas (H2.S3.M3,
 * ADR-018).</b> {@code relevar()} NO lleva {@code @Transactional}: la primera
 * transaccion toma una tanda ({@code UPDATE ... RETURNING}, corta, commitea sola), el
 * {@code kafka.send().get(timeout)} corre SIN ninguna transaccion de PostgreSQL
 * abierta, y una segunda transaccion corta marca el resultado. Antes, todo el metodo
 * estaba en una sola transaccion que envolvia tambien la llamada de red: una
 * PostgreSQL con {@code idle in transaction} mientras Kafka tarda es exactamente el
 * defecto que este refactor elimina.
 *
 * <p>Con Kafka caido no se pierde nada: los eventos se acumulan en {@code PENDIENTE}
 * y la metrica {@code aportaya.outbox.edad_mas_viejo_segundos} lo muestra antes de que
 * alguien pregunte.
 */
public class Relevo {

    private static final Logger BITACORA = LoggerFactory.getLogger(Relevo.class);

    /** Identifica QUE instancia tomo una fila — para diagnosticar un {@code TOMADO} huerfano. */
    private final String identidad = "relevo-" + UUID.randomUUID();

    private final String esquema;
    private final DSLContext dsl;
    private final KafkaTemplate<String, String> kafka;
    private final int intentosMaximos;
    private final Duration backoffBase;
    private final Duration backoffTope;
    private final Duration timeoutPublicacion;

    private final EdadDelAtraso edadDelMasViejo;
    private BrokerDisponible broker = BrokerDisponible.SIEMPRE;
    private Duration tiempoPorTanda = Duration.ofSeconds(15);
    private final Counter publicacionesOk;
    private final Counter publicacionesError;

    public Relevo(
            String esquema,
            DSLContext dsl,
            KafkaTemplate<String, String> kafka,
            MeterRegistry metricas,
            @Value("${aportaya.outbox.intentos-maximos:10}") int intentosMaximos,
            @Value("${aportaya.outbox.backoff-base:PT1S}") Duration backoffBase,
            @Value("${aportaya.outbox.backoff-tope:PT5M}") Duration backoffTope,
            @Value("${aportaya.outbox.timeout-publicacion:PT10S}") Duration timeoutPublicacion) {
        this.esquema = Objects.requireNonNull(esquema, "esquema");
        this.dsl = Objects.requireNonNull(dsl, "dsl");
        this.kafka = Objects.requireNonNull(kafka, "kafka");
        this.intentosMaximos = intentosMaximos;
        this.backoffBase = Objects.requireNonNull(backoffBase, "backoffBase");
        this.backoffTope = Objects.requireNonNull(backoffTope, "backoffTope");
        this.timeoutPublicacion = Objects.requireNonNull(timeoutPublicacion, "timeoutPublicacion");
        this.edadDelMasViejo = new EdadDelAtraso(metricas);
        metricas.gauge("aportaya.outbox.pendientes", this, r -> r.contarPorEstado("PENDIENTE")
                .doubleValue());
        metricas.gauge("aportaya.outbox.fallidos", this, r -> r.contarPorEstado("FALLIDO")
                .doubleValue());
        this.publicacionesOk = Counter.builder("aportaya.outbox.publicaciones_total")
                .tag("resultado", "ok")
                .register(metricas);
        this.publicacionesError = Counter.builder("aportaya.outbox.publicaciones_total")
                .tag("resultado", "error")
                .register(metricas);
    }

    /** N1: en un servicio es el {@link EstadoDelBroker}; sin llamarlo, el broker se da por disponible. */
    Relevo conBroker(BrokerDisponible estado) {
        this.broker = Objects.requireNonNull(estado, "estado");
        return this;
    }

    /** Cuanto puede durar una tanda; mas un envio entero tiene que entrar en los 30 s del cerrojo. */
    Relevo conTiempoPorTanda(Duration tiempo) {
        this.tiempoPorTanda = Objects.requireNonNull(tiempo, "tiempo");
        return this;
    }

    @Scheduled(fixedDelayString = "${aportaya.outbox.intervalo:PT1S}")
    @SchedulerLock(name = "outbox.relevo", lockAtMostFor = "PT30S")
    public void relevar() {
        if (!broker.disponible()) {
            // Sin broker no se toma nada: las filas siguen PENDIENTE y no gastan intentos. Contandolos, un corte de
            // unos ocho minutos las dejaba FALLIDO a la espera del barrido de rescate.
            edadDelMasViejo.fijar(SinBroker.edadDeLoPendiente(dsl, esquema));
            return;
        }
        List<Record> tomados = TandaDelOutbox.tomar(dsl, esquema, identidad, backoffTope);
        edadDelMasViejo.medir(tomados);
        publicar(tomados);
    }

    /** En orden. Lo que no llega a intentarse vuelve a PENDIENTE sin gastar un intento, y su caso no se adelanta. */
    private void publicar(List<Record> tomados) {
        long inicio = System.nanoTime();
        Set<Object> casosTrabados = new HashSet<>();
        List<Record> aDevolver = new ArrayList<>();
        for (int i = 0; i < tomados.size(); i++) {
            Record evento = tomados.get(i);
            if (casosTrabados.contains(evento.get("agregado_id"))) {
                aDevolver.add(evento);
                continue;
            }
            // Con Kafka lento, una tanda larga pasaba el cerrojo de 30 s y otra replica empezaba la suya encima.
            var salio = System.nanoTime() - inicio >= tiempoPorTanda.toNanos()
                    ? Resultado.SIN_BROKER
                    : publicarYMarcar(evento);
            if (salio == Resultado.SIN_BROKER) {
                aDevolver.addAll(tomados.subList(i, tomados.size()));
                break;
            }
            if (salio == Resultado.FALLO) {
                casosTrabados.add(evento.get("agregado_id"));
            }
        }
        if (!aDevolver.isEmpty()) {
            SinBroker.devolver(dsl, esquema, aDevolver);
        }
    }

    private enum Resultado {
        PUBLICADO,
        FALLO,
        SIN_BROKER
    }

    /**
     * Rescate de eventos atascados en FALLIDO: si Kafka estuvo caido mas tiempo que el
     * backoff maximo, los eventos no se pierden para siempre. Este barrido rescata eventos
     * en FALLIDO con mas de 5 minutos de antiguedad y los devuelve a PENDIENTE para que
     * las demas bases de datos puedan sincronizarse en consistencia eventual.
     */
    @Scheduled(fixedDelayString = "${aportaya.outbox.rescate-intervalo:PT5M}")
    @SchedulerLock(name = "outbox.relevo.rescate", lockAtMostFor = "PT1M")
    public void rescatarFallidos() {
        OffsetDateTime umbral = OffsetDateTime.now().minus(Duration.ofMinutes(5));
        int rescatados = dsl.update(DSL.table(DSL.name(esquema, "evento_dominio")))
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("intentos", Short.class), (short) 0)
                .set(DSL.field("proximo_intento_en", OffsetDateTime.class), DSL.field("now()", OffsetDateTime.class))
                .where(DSL.field("estado")
                        .eq("FALLIDO")
                        .and(DSL.field("ocurrido_en", OffsetDateTime.class).lt(umbral)))
                .execute();
        if (rescatados > 0) {
            BITACORA.warn(
                    "Relevo outbox [{}]: se rescataron {} eventos FALLIDOS para sincronizacion", esquema, rescatados);
        }
    }

    /** Kafka, fuera de cualquier transaccion de PostgreSQL; despues, tx2 corta para marcar. */
    private Resultado publicarYMarcar(Record evento) {
        UUID id = (UUID) evento.get("id");
        try {
            kafka.send(EnvelopeDeEvento.construir(evento, esquema))
                    .get(timeoutPublicacion.toMillis(), TimeUnit.MILLISECONDS);
            marcarPublicado(id);
            publicacionesOk.increment();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("relevo interrumpido", e);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            // RuntimeException: `send` lanza KafkaException en el acto si no puede ni crear el productor.
            if (!broker.comprobar()) {
                return Resultado.SIN_BROKER;
            }
            publicacionesError.increment();
            marcarFallo(evento, causaDe(e));
            return Resultado.FALLO;
        }
        return Resultado.PUBLICADO;
    }

    private Throwable causaDe(Exception e) {
        return e.getCause() != null ? e.getCause() : e;
    }

    private void marcarPublicado(UUID id) {
        dsl.update(DSL.table(DSL.name(esquema, "evento_dominio")))
                .set(DSL.field("estado", String.class), "PUBLICADO")
                .set(DSL.field("publicado_en", OffsetDateTime.class), DSL.field("now()", OffsetDateTime.class))
                .set(DSL.field("intentos", Short.class), DSL.field("intentos + 1", Short.class))
                .where(DSL.field("id").eq(id))
                .execute();
    }

    /** {@code FALLIDO} (DLQ logica, Q-03) tras {@code intentos-maximos}; si no, backoff con jitter. */
    private void marcarFallo(Record evento, Throwable causa) {
        UUID id = (UUID) evento.get("id");
        String tipo = String.valueOf(evento.get("tipo"));
        int intentosPrevios = ((Number) evento.get("intentos")).intValue();
        int intentos = intentosPrevios + 1;
        // La espera vencida de `.get()` no trae mensaje: sin esto la causa se perdia. El tipo no lleva contenido del
        // aviso.
        String mensajeError =
                Objects.requireNonNullElse(causa.getMessage(), causa.getClass().getName());
        if (mensajeError.length() > 500) {
            mensajeError = mensajeError.substring(0, 500);
        }

        var actualizacion = dsl.update(DSL.table(DSL.name(esquema, "evento_dominio")))
                .set(DSL.field("intentos", Short.class), (short) intentos)
                .set(DSL.field("ultimo_error", String.class), mensajeError);

        if (intentos >= intentosMaximos) {
            actualizacion
                    .set(DSL.field("estado", String.class), "FALLIDO")
                    .set(DSL.field("proximo_intento_en", OffsetDateTime.class), (OffsetDateTime) null)
                    .where(DSL.field("id").eq(id))
                    .execute();
            BITACORA.error("evento {} ({}) FALLIDO tras {} intentos: {}", id, tipo, intentos, mensajeError, causa);
            return;
        }

        OffsetDateTime proximoIntento = OffsetDateTime.now().plus(backoffConJitter(intentos));
        actualizacion
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("proximo_intento_en", OffsetDateTime.class), proximoIntento)
                .where(DSL.field("id").eq(id))
                .execute();
        BITACORA.warn(
                "no se pudo publicar el evento {} ({}), intento {}/{}: reintenta en {}",
                id,
                tipo,
                intentos,
                intentosMaximos,
                proximoIntento,
                causa);
    }

    /** Exponencial desde {@code backoff-base}, tope {@code backoff-tope}, jitter ±20 % (Q-02). */
    private Duration backoffConJitter(int intentos) {
        long baseMs = backoffBase.toMillis();
        long topeMs = backoffTope.toMillis();
        long exponencialMs = baseMs * (1L << Math.min(intentos - 1, 20));
        long acotadoMs = Math.min(exponencialMs, topeMs);
        double factorJitter = 1.0 + (ThreadLocalRandom.current().nextDouble(-0.2, 0.2));
        long conJitterMs = Math.max(1, Math.round(acotadoMs * factorJitter));
        return Duration.ofMillis(Math.min(conJitterMs, topeMs));
    }

    private Integer contarPorEstado(String estado) {
        return dsl.selectCount()
                .from(DSL.table(DSL.name(esquema, "evento_dominio")))
                .where(DSL.field("estado").eq(estado))
                .fetchOne(0, Integer.class);
    }
}
