package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * La causa de un envio que vence la espera. Broker y base de verdad: el productor ya conoce el tema, el broker se
 * congela y la espera del relevo vence con una excepcion que no trae mensaje.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class CausaDelFalloKafkaRepositorioTest extends BaseDePruebaMensajeria {

    private final String tipo =
            "nucleo_financiero.causa_" + UUID.randomUUID().toString().replaceAll("[^a-f]", "");

    private UUID emitir() {
        UUID caso = UUID.randomUUID();
        new Outbox(ESQUEMA)
                .emitir(dsl, new EventoDominio(tipo, "prueba", caso, Map.of("n", "contenido-del-aviso"), caso));
        return dsl.fetchOne(
                        "SELECT id FROM {0} WHERE agregado_id = {1}",
                        DSL.table(DSL.name(ESQUEMA, "evento_dominio")), DSL.val(caso))
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("un envio que vence la espera deja anotado el tipo de la falla, sin el contenido del aviso")
    void laEsperaVencidaDejaSuTipo() {
        var kafka = BaseDePrueba.kafka();
        var fabrica = new DefaultKafkaProducerFactory<String, String>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class));
        try {
            var relevo = new Relevo(
                    ESQUEMA,
                    dsl,
                    new KafkaTemplate<>(fabrica),
                    new SimpleMeterRegistry(),
                    3,
                    Duration.ofSeconds(1),
                    Duration.ofMinutes(5),
                    Duration.ofSeconds(5));
            UUID primero = emitir();
            relevo.relevar();
            assertThat(filaDe(primero).get("estado")).isEqualTo("PUBLICADO");
            UUID segundo = emitir();

            var docker = kafka.getDockerClient();
            docker.pauseContainerCmd(kafka.getContainerId()).exec();
            try {
                relevo.relevar();
            } finally {
                docker.unpauseContainerCmd(kafka.getContainerId()).exec();
            }

            var fila = filaDe(segundo);
            assertThat(fila.get("intentos", Integer.class)).isEqualTo(1);
            assertThat(fila.get("ultimo_error", String.class)).isEqualTo("java.util.concurrent.TimeoutException");

            // CU-191: ese envio, fallido de verdad contra Kafka, es el que la lista muestra.
            var contexto = new org.springframework.beans.factory.support.StaticListableBeanFactory();
            contexto.addBean("dsl", dsl);
            assertThat(new EnviosFallidos(ESQUEMA, contexto.getBeanProvider(org.jooq.DSLContext.class))
                            .pagina(null, 100)
                            .envios())
                    .filteredOn(e -> e.eventoId().equals(segundo))
                    .singleElement()
                    .satisfies(e -> {
                        assertThat(e.intentos()).isEqualTo(1);
                        assertThat(e.motivo())
                                .isEqualTo("La cola de mensajes no respondió a tiempo o el destino no existe.");
                    });
        } finally {
            fabrica.destroy();
        }
    }
}
