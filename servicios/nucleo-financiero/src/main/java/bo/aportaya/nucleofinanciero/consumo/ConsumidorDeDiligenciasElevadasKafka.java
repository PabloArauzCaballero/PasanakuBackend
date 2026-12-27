package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarNivelDeDiligencia;
import bo.aportaya.nucleofinanciero.aplicacion.AplicarNivelDeDiligencia.DiligenciaElevada;
import java.time.OffsetDateTime;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AplicarNivelDeDiligencia}: {@code cumplimiento.diligencia_elevada}. Un rechazo no marca el evento
 * como consumido; los reintentos y la cola de fallos son los de la plataforma.
 */
@Component
public class ConsumidorDeDiligenciasElevadasKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeDiligenciasElevadasKafka.class);

    private final AplicarNivelDeDiligencia niveles;

    public ConsumidorDeDiligenciasElevadasKafka(AplicarNivelDeDiligencia niveles) {
        this.niveles = niveles;
    }

    @KafkaListener(
            topics = "aportaya.cumplimiento.diligencia_elevada",
            groupId = "${spring.application.name}-diligencias")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var diligencia = leer(registro);
        // Solo identificadores y el resultado: el nivel de una persona no va al log (regla 90.2.1).
        BITACORA.info("diligencia elevada {} -> {}", diligencia.eventoId(), niveles.aplicar(diligencia));
    }

    static DiligenciaElevada leer(ConsumerRecord<String, String> registro) {
        var sobre = SobreDeEvento.de(registro);
        // Un evento anterior al campo se ordena por la hora en que se escribio, que es la de la decision.
        String decidida = sobre.opcional("elevadaEn").orElseGet(sobre::ocurridoEn);
        return new DiligenciaElevada(
                sobre.eventoId(),
                sobre.correlationId(),
                sobre.uuid("usuarioId"),
                sobre.texto("nivel"),
                OffsetDateTime.parse(decidida));
    }
}
