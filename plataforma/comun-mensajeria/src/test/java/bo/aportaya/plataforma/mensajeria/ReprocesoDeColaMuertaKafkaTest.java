package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.Consumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * B-13 · la cola muerta se puede reprocesar, y reprocesar no entra en bucle. Broker real; el mismo contexto que
 * {@link ColaMuertaKafkaTest} (auto-configuracion de Kafka + {@link ConfiguracionMensajeria}).
 *
 * <p>{@code @Timeout(180s)}: broker real y varias uniones a grupo de consumo.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ReprocesoDeColaMuertaKafkaTest {

    private static final String SIN_PERMISO = "prueba.dlt.permiso." + UUID.randomUUID();
    private static final String BUCLE = "prueba.dlt.bucle." + UUID.randomUUID();
    /** El permiso de la base, revocado al principio y devuelto despues (el caso de REV-8: grupos.periodo_abierto). */
    static final java.util.concurrent.atomic.AtomicBoolean PERMISO = new java.util.concurrent.atomic.AtomicBoolean();

    static final java.util.List<String> APLICADOS = new java.util.concurrent.CopyOnWriteArrayList<>();
    static final AtomicInteger INTENTOS_BUCLE = new AtomicInteger();

    public static String sinPermiso() {
        return SIN_PERMISO;
    }

    public static String bucle() {
        return BUCLE;
    }

    static class Oyentes {
        /** Idempotente por event_id, como todo consumidor de la casa: el reproceso no duplica el efecto. */
        @KafkaListener(
                topics = "#{T(bo.aportaya.plataforma.mensajeria.ReprocesoDeColaMuertaKafkaTest).sinPermiso()}",
                groupId = "dlt-permiso")
        void aplicar(org.apache.kafka.clients.consumer.ConsumerRecord<String, String> registro) {
            if (!PERMISO.get()) {
                // La misma excepcion que traduce Spring de un «permission denied» de PostgreSQL (SQLSTATE 42501).
                throw new org.springframework.dao.PermissionDeniedDataAccessException(
                        "permiso denegado para la tabla", null);
            }
            String id = new String(registro.headers().lastHeader("event_id").value(), StandardCharsets.UTF_8);
            if (!APLICADOS.contains(id)) {
                APLICADOS.add(id);
            }
        }

        /** R12-12: la causa NUNCA se corrige; el reproceso no puede entrar en bucle. */
        @KafkaListener(
                topics = "#{T(bo.aportaya.plataforma.mensajeria.ReprocesoDeColaMuertaKafkaTest).bucle()}",
                groupId = "dlt-bucle")
        void siempreSinCorregir(String valor) {
            INTENTOS_BUCLE.incrementAndGet();
            throw new IllegalArgumentException("sigue ilegible");
        }
    }

    @Test
    @DisplayName(
            "B-13 (REV-8): Dado un consumidor que falla por permiso · Cuando se agotan los reintentos · Entonces el evento queda en la DLT, se cuenta, y al devolver el permiso el reproceso lo aplica UNA vez")
    void fallaPorPermisoYSeRecuperaReprocesando() {
        PERMISO.set(false);
        ColaMuertaKafkaTest.contexto().withBean(Oyentes.class).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            @SuppressWarnings("unchecked")
            KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
            var metricas = ctx.getBean(io.micrometer.core.instrument.MeterRegistry.class);
            ColaMuertaKafkaTest.publicar(
                    plantilla, SIN_PERMISO, UUID.randomUUID().toString());

            // El evento NO se pierde: queda en la DLT (antes, el offset se confirmaba y desaparecia).
            assertThat(ColaMuertaKafkaTest.leerColaMuerta(SIN_PERMISO)).hasSize(1);
            assertThat(APLICADOS).isEmpty();
            esperarHasta(() -> metricas.find(AvisoDeColaMuerta.METRICA)
                            .tag("topico", SIN_PERMISO)
                            .counter()
                    != null);
            assertThat(metricas.get(AvisoDeColaMuerta.METRICA)
                            .tag("topico", SIN_PERMISO)
                            .counter()
                            .count())
                    .isEqualTo(1.0);

            // Se corrige la causa (GRANT) y operaciones reprocesa la DLT.
            PERMISO.set(true);
            var reproceso = ctx.getBean(ReprocesoDeColaMuerta.class);
            assertThat(reproceso.reprocesar(SIN_PERMISO, Duration.ofSeconds(60)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(1, 0));
            esperarHasta(() -> APLICADOS.size() == 1);
            // Reprocesar otra vez no encuentra nada nuevo: el grupo de reproceso ya avanzo.
            assertThat(reproceso.reprocesar(SIN_PERMISO, Duration.ofSeconds(15)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(0, 0));
            assertThat(APLICADOS).hasSize(1);
        });
    }

    @Test
    @DisplayName(
            "R12-12: Dado un mensaje cuya causa NO se corrige · Cuando se reprocesa una y otra vez · Entonces cada corrida republica a lo sumo una vez y al tope queda ESTACIONADO, sin bucle")
    void elReprocesoNoEntraEnBucle() {
        ColaMuertaKafkaTest.contexto().withBean(Oyentes.class).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            @SuppressWarnings("unchecked")
            KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
            var metricas = ctx.getBean(io.micrometer.core.instrument.MeterRegistry.class);
            var reproceso = ctx.getBean(ReprocesoDeColaMuerta.class);
            java.util.function.DoubleSupplier muertos = () -> {
                var c = metricas.find(AvisoDeColaMuerta.METRICA)
                        .tag("topico", BUCLE)
                        .counter();
                return c == null ? 0 : c.count();
            };
            ColaMuertaKafkaTest.publicar(plantilla, BUCLE, UUID.randomUUID().toString());
            esperarHasta(() -> muertos.getAsDouble() == 1.0);

            for (int vuelta = 1; vuelta <= 3; vuelta++) {
                assertThat(reproceso.reprocesar(BUCLE, Duration.ofSeconds(30)))
                        .as("vuelta %d", vuelta)
                        .isEqualTo(new ReprocesoDeColaMuerta.Resultado(1, 0));
                int esperado = vuelta + 1;
                esperarHasta(() -> muertos.getAsDouble() == esperado);
            }
            // Al tope (3): no se republica mas, queda estacionado y se cuenta.
            assertThat(reproceso.reprocesar(BUCLE, Duration.ofSeconds(30)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(0, 1));
            assertThat(metricas.get(ReprocesoDeColaMuerta.METRICA_ESTACIONADO)
                            .tag("topico", BUCLE + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA)
                            .counter()
                            .count())
                    .isEqualTo(1.0);
            // 1 intento original + 3 reprocesos: ni uno mas (antes, 13 175 en 30 s).
            assertThat(INTENTOS_BUCLE.get()).isEqualTo(4);
            assertThat(muertos.getAsDouble()).isEqualTo(4.0);
        });
    }

    @Test
    @DisplayName(
            "B-13: Dado un mensaje que cae en la cola muerta DURANTE la corrida · Cuando la corrida lo lee · Entonces no lo confirma y la proxima lo republica")
    void loQueCaeDuranteLaCorridaQuedaParaLaProxima() {
        String topico = "prueba.dlt.durante." + UUID.randomUUID();
        String muerta = topico + ConfiguracionMensajeria.SUFIJO_COLA_MUERTA;
        ColaMuertaKafkaTest.contexto().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            @SuppressWarnings("unchecked")
            KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
            try (var admin = Admin.create(
                    Map.of("bootstrap.servers", (Object) BaseDePrueba.kafka().getBootstrapServers()))) {
                admin.createTopics(List.of(new NewTopic(muerta, 2, (short) 1)))
                        .all()
                        .get(30, TimeUnit.SECONDS);
            }
            caer(plantilla, muerta, 0);
            caer(plantilla, muerta, 1);
            ConsumerFactory<?, ?> reales = ctx.getBean(ConsumerFactory.class);
            // Otros dos caen en la particion 0 justo despues de que la corrida fijo su limite.
            var reproceso = new ReprocesoDeColaMuerta(
                    plantilla,
                    alFijarElLimite(reales, () -> {
                        caer(plantilla, muerta, 0);
                        caer(plantilla, muerta, 0);
                    }),
                    3,
                    null);

            assertThat(reproceso.reprocesar(topico, Duration.ofSeconds(60)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(2, 0));

            var siguiente = ctx.getBean(ReprocesoDeColaMuerta.class);
            assertThat(siguiente.reprocesar(topico, Duration.ofSeconds(60)))
                    .as("los dos que cayeron durante la corrida anterior")
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(2, 0));
            assertThat(siguiente.reprocesar(topico, Duration.ofSeconds(15)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(0, 0));
        });
    }

    private static void caer(KafkaTemplate<Object, Object> plantilla, String muerta, int particion) throws Exception {
        plantilla.send(muerta, particion, "agregado-1", "{}").get(30, TimeUnit.SECONDS);
    }

    /** La fabrica real; su consumidor corre {@code durante} apenas entrega los offsets finales. */
    private static ConsumerFactory<?, ?> alFijarElLimite(ConsumerFactory<?, ?> reales, Accion durante) {
        return interceptar(
                ConsumerFactory.class,
                reales,
                "createConsumer",
                lector -> interceptar(Consumer.class, lector, "endOffsets", fin -> {
                    durante.correr();
                    return fin;
                }));
    }

    private interface Accion {
        void correr() throws Exception;
    }

    private interface Cambio {
        Object de(Object resultado) throws Exception;
    }

    private static <T> T interceptar(Class<T> tipo, Object real, String metodo, Cambio cambio) {
        return tipo.cast(Proxy.newProxyInstance(tipo.getClassLoader(), new Class<?>[] {tipo}, (p, m, args) -> {
            Object resultado = m.invoke(real, args);
            return m.getName().equals(metodo) ? cambio.de(resultado) : resultado;
        }));
    }

    /** Espera por condicion (regla 80.3.4), con tope. */
    private static void esperarHasta(java.util.function.BooleanSupplier condicion) throws InterruptedException {
        long hasta = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (!condicion.getAsBoolean()) {
            assertThat(System.nanoTime()).as("condicion no cumplida a tiempo").isLessThan(hasta);
            TimeUnit.MILLISECONDS.sleep(200);
        }
    }
}
