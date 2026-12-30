package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ReversarConBilletera;
import bo.aportaya.nucleofinanciero.consumo.ConsumidorDeAsientosKafka;
import bo.aportaya.plataforma.mensajeria.ConfiguracionMensajeria;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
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
 * El pago y su devolucion viajan por temas distintos, sin orden entre si y pueden repetirse. Broker, base y rol reales, y los casos
 * de uso de verdad: los dobles solo ponen el rol del servicio, que en la prueba no lo da la conexion.
 */
class CU24EntregaDevueltaKafkaTest extends BaseDeEntregas {

    @Configuration
    @Import(ConsumidorDeAsientosKafka.class)
    static class Escucha {
        @Bean
        LockProvider lockProvider() {
            return configuracion -> Optional.empty();
        }

        @Bean
        bo.aportaya.nucleofinanciero.aplicacion.AsentarRecuperacionDelFondo recuperaciones() {
            return org.mockito.Mockito.mock(bo.aportaya.nucleofinanciero.aplicacion.AsentarRecuperacionDelFondo.class);
        }

        @Bean
        ConsumoDeAsientos consumo() {
            return mock(ConsumoDeAsientos.class);
        }

        @Bean
        ReversarConBilletera conRolDevueltas() {
            var doble = mock(ReversarConBilletera.class);
            when(doble.procesar(any())).thenAnswer(l -> devolver(l.getArgument(0, EventoRecibido.class)));
            return doble;
        }

        @Bean
        AsentarConBilletera conRolEntregas() {
            var doble = mock(AsentarConBilletera.class);
            when(doble.procesar(any())).thenAnswer(l -> entregar(l.getArgument(0, EventoRecibido.class)));
            return doble;
        }
    }

    @Test
    @DisplayName(
            "fuera de orden y repetida: la devolución antes que su pago, dos veces, y detrás el pago nuevo: el libro queda con un pago vivo")
    void devolucionAntesQueElPago() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var devuelta = devolucion(id, a.grupo(), 1, "500.00", "0.00");
        new ApplicationContextRunner()
                .withInitializer(
                        c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class, ConfiguracionMensajeria.class))
                .withUserConfiguration(Escucha.class)
                .withPropertyValues(
                        "spring.application.name=devuelta-" + UUID.randomUUID(),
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
                    enviar(kafka, devuelta);
                    enviar(kafka, devuelta);
                    enviar(kafka, devolucion(id, a.grupo(), 1, "500.00", "0.00"));
                    TimeUnit.SECONDS.sleep(1);
                    enviar(kafka, pago(id, a.grupo(), 1, "500.00", "0.00"));
                    enviar(kafka, pago(id, a.grupo(), 2, "500.00", "0.00"));

                    long hasta = System.nanoTime() + Duration.ofSeconds(60).toNanos();
                    while (asientosDe(id) < 3 && System.nanoTime() < hasta) {
                        TimeUnit.MILLISECONDS.sleep(200);
                    }
                    TimeUnit.SECONDS.sleep(2); // que terminen de leerse las repetidas
                    assertThat(asientosDe(id))
                            .as("pago, contra-asiento y pago nuevo")
                            .isEqualTo(3);
                    assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
                });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void enviar(KafkaTemplate kafka, EventoRecibido evento) throws Exception {
        var r = new ProducerRecord<>(
                "aportaya." + evento.tipo(), "clave", evento.carga().toString());
        r.headers().add("type", evento.tipo().getBytes(StandardCharsets.UTF_8));
        r.headers().add("event_id", evento.eventoId().toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", evento.correlationId().toString().getBytes(StandardCharsets.UTF_8));
        kafka.send(r).get(30, TimeUnit.SECONDS);
    }
}
