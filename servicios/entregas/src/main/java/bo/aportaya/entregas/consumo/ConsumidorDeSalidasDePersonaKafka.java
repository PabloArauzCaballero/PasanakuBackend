package bo.aportaya.entregas.consumo;

import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.entregas.aplicacion.AplicarSalidasDePersona.SalidasActualizadas;
import bo.aportaya.entregas.dominio.OrigenDeSalidas;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AplicarSalidasDePersona}. Siempre encendido: una orden tambien la emite una persona. */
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
        JsonNode cuerpo = LecturaDelSobre.cuerpo(registro);
        JsonNode habilitadas = cuerpo.path("habilitadas");
        if (!habilitadas.isBoolean()) {
            throw new IllegalArgumentException("El evento no trae habilitadas como verdadero o falso");
        }
        return new SalidasActualizadas(
                LecturaDelSobre.cabecera(registro, "event_id"),
                LecturaDelSobre.cabecera(registro, "correlation_id"),
                OrigenDeSalidas.delTopico(registro.topic()),
                LecturaDelSobre.uuid(cuerpo, "usuarioId"),
                habilitadas.booleanValue(),
                OffsetDateTime.parse(LecturaDelSobre.texto(cuerpo, "decididaEn")));
    }
}
