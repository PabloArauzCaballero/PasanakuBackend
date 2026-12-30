package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import java.time.OffsetDateTime;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AplicarSalidasDePersona}. Un rechazo no marca el evento como consumido; los reintentos y la cola
 * de fallos son los de la plataforma.
 */
@Component
public class ConsumidorDeSalidasDePersonaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeSalidasDePersonaKafka.class);

    private final AplicarSalidasDePersona salidas;

    public ConsumidorDeSalidasDePersonaKafka(AplicarSalidasDePersona salidas) {
        this.salidas = salidas;
    }

    @KafkaListener(
            topics = {"aportaya.cumplimiento.salidas_actualizadas", "aportaya.identidad.salidas_actualizadas"},
            groupId = "${spring.application.name}-salidas")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var cambio = leer(registro);
        // Ni de quien es ni en que sentido cambio: eso no va al log (regla 90.2.1 y deber de reserva).
        BITACORA.info("salidas actualizadas {} -> {}", cambio.eventoId(), salidas.aplicar(cambio));
    }

    static SalidasActualizadas leer(ConsumerRecord<String, String> registro) {
        var sobre = SobreDeEvento.de(registro);
        return new SalidasActualizadas(
                sobre.eventoId(),
                sobre.correlationId(),
                OrigenDeSalidas.delTopico(registro.topic()),
                sobre.uuid("usuarioId"),
                sobre.booleano("habilitadas"),
                OffsetDateTime.parse(sobre.texto("decididaEn")));
    }
}
