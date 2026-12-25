package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.ConfiguracionMensajeria;
import bo.aportaya.plataforma.mensajeria.ReprocesoDeColaMuerta;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.consumo.ConfiguracionDeRechazos;
import bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * CU-72 · los avisos que ya cayeron en la cola muerta se recuperan: consumidor real, Kafka y PostgreSQL reales. El mayor es
 * un doble que primero rechaza (como hacia con todo grupo nuevo) y despues contesta.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class SelloDesdeLaColaMuertaResilienciaTest extends BaseDeSelloDesdeElMayor {

    private static final String TOPICO = "aportaya.aportes.periodo_recaudado";

    private static CU72SellarAlRecaudarseElPeriodo caso;

    /** Sin {@code @Configuration}: {@code ArranqueTest} escanea este paquete y la tomaria como parte del servicio. */
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Oyente {
        @Bean
        PlatformTransactionManager transacciones() {
            return transaccion.getTransactionManager();
        }

        @Bean
        CU72SellarAlRecaudarseElPeriodo sello() {
            return caso;
        }

        @Bean
        ConsumidorDePeriodoRecaudadoKafka consumidor(CU72SellarAlRecaudarseElPeriodo sello) {
            return new ConsumidorDePeriodoRecaudadoKafka(sello);
        }
    }

    @Test
    @DisplayName(
            "un rechazo va a la cola muerta sin reintentos; corregida la causa, reprocesar dos veces deja un bloque")
    void recuperar() throws Exception {
        caso = conDuenos();
        RECHAZA.set(true);
        UUID grupo = fixtura.grupo();
        UUID periodo = UUID.randomUUID();
        new ApplicationContextRunner()
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Oyente.class)
                .withUserConfiguration(ConfiguracionDeRechazos.class)
                .withBean(net.javacrumbs.shedlock.core.LockProvider.class, () -> x -> Optional.empty())
                .withPropertyValues(
                        "spring.kafka.bootstrap-servers=" + BaseDePrueba.kafka().getBootstrapServers(),
                        "spring.kafka.consumer.auto-offset-reset=earliest",
                        "spring.application.name=transparencia",
                        "aportaya.esquema=transparencia",
                        "aportaya.outbox.habilitado=false",
                        // Si se reintentara, el primer reintento tardaria mas que la espera de esta prueba.
                        "aportaya.kafka.reintentos.espera-inicial=PT5M",
                        "aportaya.kafka.reintentos.espera-maxima=PT5M")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    @SuppressWarnings("unchecked")
                    KafkaTemplate<Object, Object> kafka = ctx.getBean(KafkaTemplate.class);
                    var reproceso = ctx.getBean(ReprocesoDeColaMuerta.class);
                    publicar(kafka, TOPICO, grupo, periodo);
                    esperar(() -> republicados(reproceso) == 1, "llega a la cola muerta sin reintentos");
                    // Ese reproceso fue con la causa sin corregir: vuelve a la cola muerta y sigue sin bloque.
                    RECHAZA.set(false);
                    esperar(() -> republicados(reproceso) == 1 || bloquesDe(grupo) == 1, "vuelve y se reprocesa");
                    esperar(() -> bloquesDe(grupo) == 1, "el grupo queda sellado");

                    // El mismo aviso otra vez, como si lo reprocesaran de nuevo, y detras otro grupo que marca el
                    // final.
                    publicar(kafka, TOPICO, grupo, periodo);
                    UUID testigo = fixtura.grupo();
                    publicar(kafka, TOPICO, testigo, UUID.randomUUID());
                    esperar(() -> bloquesDe(testigo) == 1, "el testigo queda sellado");
                    assertThat(bloquesDe(grupo)).isEqualTo(1);
                    assertThat(marcasDe(periodo)).isEqualTo(1);
                });
    }

    private static int republicados(ReprocesoDeColaMuerta reproceso) {
        try {
            return reproceso.reprocesar(TOPICO, Duration.ofSeconds(5)).republicados();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void publicar(KafkaTemplate<Object, Object> kafka, String topico, UUID grupo, UUID periodo)
            throws Exception {
        var r = new ProducerRecord<Object, Object>(
                topico,
                grupo.toString(),
                "{\"periodoId\":\"%s\",\"grupoId\":\"%s\",\"motivo\":\"COMPLETO\",\"ocurridoEn\":\"%s\"}"
                        .formatted(periodo, grupo, T0.plusDays(3)));
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        kafka.send(r).get(30, TimeUnit.SECONDS);
    }

    private static void esperar(BooleanSupplier condicion, String que) throws InterruptedException {
        long hasta = System.nanoTime() + Duration.ofSeconds(40).toNanos();
        while (!condicion.getAsBoolean()) {
            assertThat(System.nanoTime()).as(que).isLessThan(hasta);
            TimeUnit.MILLISECONDS.sleep(200);
        }
    }
}
