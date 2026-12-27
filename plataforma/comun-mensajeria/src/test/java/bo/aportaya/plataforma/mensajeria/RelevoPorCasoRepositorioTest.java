package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;

/** 166 · los avisos de un mismo caso salen en orden aunque uno falle, haya dos relevos o Kafka este lento. */
class RelevoPorCasoRepositorioTest extends BaseDePruebaMensajeria {

    private static final Table<?> EVENTOS = DSL.table(DSL.name(ESQUEMA, "evento_dominio"));
    private static final Duration UN_RATO = Duration.ofMinutes(1);

    private final Outbox outbox = new Outbox(ESQUEMA);
    private final UUID caso = UUID.randomUUID();
    private final UUID otroCaso = UUID.randomUUID();
    private final List<String> publicados = Collections.synchronizedList(new ArrayList<>());
    private final Set<String> fallan = Collections.synchronizedSet(new HashSet<>());
    private Runnable alEnviar = () -> {};

    private void emitir(UUID agregado, String marca) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.evento_de_prueba",
                        "prueba",
                        agregado,
                        Map.of("n", marca),
                        UUID.randomUUID()));
    }

    @SuppressWarnings("unchecked")
    private Relevo relevo(int intentosMaximos, Duration espera) {
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        when(kafka.send(any(Message.class))).thenAnswer(inv -> {
            alEnviar.run();
            String marca = String.valueOf(((Message<?>) inv.getArgument(0)).getPayload())
                    .replaceAll(".*\"n\"\\s*:\\s*\"([^\"]+)\".*", "$1");
            if (fallan.contains(marca)) {
                return CompletableFuture.failedFuture(new IllegalStateException("no se pudo (prueba)"));
            }
            publicados.add(marca);
            return CompletableFuture.completedFuture(mock(SendResult.class));
        });
        return new Relevo(
                ESQUEMA,
                dsl,
                kafka,
                new SimpleMeterRegistry(),
                intentosMaximos,
                espera,
                Duration.ofMinutes(5),
                Duration.ofSeconds(2));
    }

    private Map<String, String> estados() {
        Map<String, String> r = new HashMap<>();
        dsl.fetch("SELECT payload->>'n' AS n, estado, intentos FROM {0}", EVENTOS)
                .forEach(f -> r.put(
                        f.get("n", String.class), f.get("estado", String.class) + " " + f.get("intentos", int.class)));
        return r;
    }

    private void laPrimeraFueTomadaHace(int minutos) {
        dsl.execute(
                """
                UPDATE {0} SET estado = 'TOMADO', tomado_en = now() - make_interval(mins => {1})
                 WHERE payload->>'n' = 'iniciada'
                """,
                EVENTOS, DSL.val(minutos));
    }

    private void yaPasoLaEspera() {
        dsl.execute(
                "UPDATE {0} SET proximo_intento_en = now() - interval '1 second' WHERE proximo_intento_en IS NOT NULL",
                EVENTOS);
    }

    @Test
    @DisplayName("el primero falla: el segundo del mismo caso espera sin gastar intentos, y otro caso sale")
    void elSegundoEspera() {
        emitir(caso, "iniciada");
        emitir(caso, "aprobada");
        emitir(otroCaso, "otro");
        fallan.add("iniciada");
        var relevo = relevo(10, UN_RATO);

        relevo.relevar();
        relevo.relevar(); // el primero sigue esperando su reintento: el segundo tampoco sale en la vuelta siguiente

        assertThat(publicados).containsExactly("otro");
        assertThat(estados()).containsEntry("iniciada", "PENDIENTE 1").containsEntry("aprobada", "PENDIENTE 0");

        fallan.clear();
        yaPasoLaEspera();
        relevo.relevar();
        assertThat(publicados).containsExactly("otro", "iniciada", "aprobada");
    }

    @Test
    @DisplayName("el primero agoto sus intentos (FALLIDO): sigue reteniendo a los de su caso")
    void elFallidoRetiene() {
        emitir(caso, "iniciada");
        emitir(caso, "aprobada");
        fallan.add("iniciada");
        var relevo = relevo(1, UN_RATO);

        relevo.relevar();
        relevo.relevar();

        assertThat(estados()).containsEntry("iniciada", "FALLIDO 1").containsEntry("aprobada", "PENDIENTE 0");
        assertThat(publicados).isEmpty();
    }

    @Test
    @DisplayName("lo que otro relevo tiene tomado tambien retiene; si ese relevo murio, salen los dos en orden")
    void loTomadoPorOtroRetiene() {
        emitir(caso, "iniciada");
        emitir(caso, "aprobada");
        laPrimeraFueTomadaHace(1);
        var relevo = relevo(10, UN_RATO);

        relevo.relevar();
        assertThat(publicados).isEmpty();

        laPrimeraFueTomadaHace(10);
        relevo.relevar();
        assertThat(publicados).containsExactly("iniciada", "aprobada");
    }

    @Test
    @DisplayName("Kafka lento: la tanda se corta por tiempo y lo que sobra vuelve sin gastar intentos, en orden")
    void laTandaLentaSeCorta() {
        for (int i = 1; i <= 4; i++) {
            emitir(caso, "a" + i);
        }
        alEnviar = () -> dormir(60);
        var relevo = relevo(10, UN_RATO).conTiempoPorTanda(Duration.ofMillis(50));

        relevo.relevar();
        assertThat(publicados).containsExactly("a1");
        assertThat(estados()).containsEntry("a2", "PENDIENTE 0").containsEntry("a4", "PENDIENTE 0");

        for (int i = 0; i < 3; i++) {
            relevo.relevar();
        }
        assertThat(publicados).containsExactly("a1", "a2", "a3", "a4");
    }

    @Test
    @DisplayName("concurrencia: cuatro relevos a la vez, con fallos al azar, no dan vuelta ningun caso ni repiten")
    void variosRelevosNoDesordenan() throws Exception {
        int casos = 40;
        int porCaso = 6;
        for (int n = 0; n < porCaso; n++) {
            for (int c = 0; c < casos; c++) {
                emitir(new UUID(7, c), c + "-" + n);
            }
        }
        var vueltas = new AtomicInteger();
        // Uno de cada cinco envios falla la primera vez que se mira.
        alEnviar = () -> {
            if (vueltas.incrementAndGet() % 5 == 0) {
                throw new IllegalStateException("corte breve (prueba)");
            }
        };
        int total = casos * porCaso;
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(4);
        try {
            var corridas = new ArrayList<java.util.concurrent.Future<?>>();
            for (int h = 0; h < 4; h++) {
                var relevo = relevo(1000, Duration.ofMillis(1));
                corridas.add(hilos.submit(() -> {
                    largada.await();
                    for (int i = 0; i < 400 && publicados.size() < total; i++) {
                        relevo.relevar();
                    }
                    return null;
                }));
            }
            largada.countDown();
            for (var corrida : corridas) {
                corrida.get(2, TimeUnit.MINUTES);
            }
        } finally {
            hilos.shutdownNow();
        }

        assertThat(publicados).hasSize(total).doesNotHaveDuplicates();
        for (int c = 0; c < casos; c++) {
            String prefijo = c + "-";
            assertThat(publicados.stream().filter(p -> p.startsWith(prefijo)).toList())
                    .as("caso %s", c)
                    .isSorted()
                    .hasSize(porCaso);
        }
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
