package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.kafka.core.KafkaTemplate;

/** CU-191 · la bandeja lee las colas muertas de un broker real, sin el cuerpo y sin consumir nada. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class LectorDeColasMuertasKafkaTest {

    private static void muerto(KafkaTemplate<Object, Object> plantilla, String topico, String evento, int reprocesos)
            throws Exception {
        var r = new ProducerRecord<Object, Object>(topico + ".DLT", "k", "{\"monto\":\"secreto\"}");
        r.headers().add("event_id", evento.getBytes(StandardCharsets.UTF_8));
        r.headers().add("kafka_dlt-exception-fqcn", "org.x.Envoltura".getBytes(StandardCharsets.UTF_8));
        r.headers()
                .add(
                        "kafka_dlt-exception-cause-fqcn",
                        "java.net.SocketTimeoutException".getBytes(StandardCharsets.UTF_8));
        if (reprocesos > 0) {
            r.headers()
                    .add(
                            ReprocesoDeColaMuerta.CABECERA_REPROCESOS,
                            String.valueOf(reprocesos).getBytes(StandardCharsets.UTF_8));
        }
        plantilla.send(r).get(30, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName(
            "Dado lo que cayo · Cuando se lista · Entonces esta lo pendiente y lo estacionado, y listar no consume")
    void listaSinConsumirYElReprocesoLoVacia() {
        String topico =
                "aportaya.prueba.bandeja_" + UUID.randomUUID().toString().replaceAll("[^a-f]", "");
        ColaMuertaKafkaTest.contexto().run(ctx -> {
            assertThat(ctx).hasNotFailed();
            @SuppressWarnings("unchecked")
            KafkaTemplate<Object, Object> plantilla = ctx.getBean(KafkaTemplate.class);
            var lector = ctx.getBean(LectorDeColasMuertas.class);
            var reproceso = ctx.getBean(ReprocesoDeColaMuerta.class);
            assertThat(lector.de(topico)).isEmpty();

            muerto(plantilla, topico, "evento-1", 0);
            muerto(plantilla, topico, "evento-2", 3);

            var antes = lector.de(topico);
            assertThat(antes)
                    .extracting(m -> m.eventoId() + " " + m.situacion() + " " + m.causa())
                    .containsExactlyInAnyOrder(
                            "evento-1 PENDIENTE java.net.SocketTimeoutException",
                            "evento-2 ESTACIONADO java.net.SocketTimeoutException");
            assertThat(lector.de(topico)).isEqualTo(antes);
            assertThat(lector.listar())
                    .filteredOn(m -> m.topico().equals(topico))
                    .hasSize(2);

            // Con lugar para uno solo por particion, el mas viejo no se lee y la bandeja lo dice.
            @SuppressWarnings("unchecked")
            var consumidores = (org.springframework.kafka.core.ConsumerFactory<Object, Object>)
                    ctx.getBean(org.springframework.kafka.core.ConsumerFactory.class);
            var angosta = new LectorDeColasMuertas(consumidores, 3, 1).bandeja();
            assertThat(angosta.recortada()).isTrue();
            assertThat(angosta.mensajes())
                    .filteredOn(m -> m.topico().equals(topico))
                    .hasSize(1);

            // En el borde justo (dos registros, lugar para dos) se miro todo.
            var justa = new LectorDeColasMuertas(consumidores, 3, 2).lectura(topico);
            assertThat(justa.recortada()).isFalse();
            assertThat(justa.mensajes()).hasSize(2);
            // Sin tiempo para leer: la lista vacia no puede pasar por «no hay pendientes».
            var cortada = new LectorDeColasMuertas(consumidores, 3, 100, Duration.ZERO).lectura(topico);
            assertThat(cortada.mensajes()).isEmpty();
            assertThat(cortada.recortada()).isTrue();

            assertThat(reproceso.reprocesar(topico, Duration.ofSeconds(60)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(1, 1));
            assertThat(lector.de(topico))
                    .extracting(LectorDeColasMuertas.MensajeMuerto::eventoId)
                    .containsExactly("evento-2");
            assertThat(reproceso.reprocesar(topico, Duration.ofSeconds(15)))
                    .isEqualTo(new ReprocesoDeColaMuerta.Resultado(0, 0));
        });
    }
}
