package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.AsentarRecuperacionDelFondo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Salida;
import bo.aportaya.nucleofinanciero.aplicacion.ReversarConBilletera;
import bo.aportaya.plataforma.mensajeria.ConfiguracionMensajeria;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import net.javacrumbs.shedlock.core.LockProvider;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * La entrega que se cubrio con el fondo necesita que la cobertura entre antes en la billetera del grupo, y las dos llegan por
 * temas distintos. Con un solo oyente, la entrega adelantada se reintentaba y la cobertura, detras, no se leia hasta que la
 * entrega terminaba en la cola muerta. Broker real; los casos de uso son dobles que solo imponen ese orden.
 */
class CU24EntregaAdelantadaKafkaTest {

    private static final String ENTREGA = "entregas.desembolso_acreditado";
    private static final String COBERTURA = "garantia.cobertura_aplicada";
    private static final List<String> ASENTADOS = new CopyOnWriteArrayList<>();

    @Configuration
    @Import(ConsumidorDeAsientosKafka.class)
    static class Escucha {
        @Bean
        LockProvider lockProvider() {
            return configuracion -> Optional.empty();
        }

        @Bean
        AsentarRecuperacionDelFondo recuperaciones() {
            return mock(AsentarRecuperacionDelFondo.class);
        }

        @Bean
        ConsumoDeAsientos consumo() {
            return mock(ConsumoDeAsientos.class);
        }

        @Bean
        ReversarConBilletera devueltas() {
            return mock(ReversarConBilletera.class);
        }

        @Bean
        AsentarConBilletera conBilletera() {
            var doble = mock(AsentarConBilletera.class);
            when(doble.procesar(any())).thenAnswer(llamada -> {
                String tipo = llamada.getArgument(0, EventoRecibido.class).tipo();
                if (tipo.equals(ENTREGA) && !ASENTADOS.contains(COBERTURA)) {
                    throw new IllegalStateException("la billetera del grupo todavia no alcanza");
                }
                ASENTADOS.add(tipo);
                return new Salida(Resultado.REGISTRADO, Optional.of(UUID.randomUUID()));
            });
            return doble;
        }
    }

    private static ProducerRecord<String, String> aviso(String tipo) {
        var r = new ProducerRecord<>("aportaya." + tipo, "clave", "{}");
        r.headers().add("type", tipo.getBytes(StandardCharsets.UTF_8));
        r.headers().add("event_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    @Test
    @DisplayName(
            "fuera de orden: la entrega que llega antes que su cobertura no impide leerla, y las dos quedan asentadas")
    void entregaAdelantada() {
        new ApplicationContextRunner()
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Escucha.class)
                .withPropertyValues(
                        "spring.application.name=orden-" + UUID.randomUUID(),
                        "spring.kafka.bootstrap-servers=" + BaseDePrueba.kafka().getBootstrapServers(),
                        "spring.kafka.consumer.auto-offset-reset=earliest",
                        "aportaya.contabilidad.consumo-de-asientos.habilitado=true",
                        "aportaya.kafka.reintentos.maximo=8",
                        "aportaya.kafka.reintentos.espera-inicial=PT1S",
                        "aportaya.kafka.reintentos.espera-maxima=PT4S",
                        "aportaya.esquema=prueba",
                        "aportaya.outbox.habilitado=false")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    var kafka = ctx.getBean(KafkaTemplate.class);
                    enviar(kafka, aviso(ENTREGA));
                    TimeUnit.SECONDS.sleep(1);
                    enviar(kafka, aviso(COBERTURA));

                    long hasta = System.nanoTime() + Duration.ofSeconds(60).toNanos();
                    while (ASENTADOS.size() < 2 && System.nanoTime() < hasta) {
                        TimeUnit.MILLISECONDS.sleep(200);
                    }
                    assertThat(ASENTADOS).containsExactly(COBERTURA, ENTREGA);
                });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void enviar(KafkaTemplate kafka, ProducerRecord<String, String> aviso) throws Exception {
        kafka.send(aviso).get(30, TimeUnit.SECONDS);
    }
}
