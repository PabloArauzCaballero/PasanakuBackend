package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.DisolucionAprobadaPorElGrupo;
import bo.aportaya.garantia.aplicacion.DisolucionAprobadaPorElGrupo.AcuerdoResuelto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * H3.S4.M5 · el borde con Kafka de {@link DisolucionAprobadaPorElGrupo}: escucha {@code grupos.acuerdo_resuelto}. Un
 * mensaje mal formado se RECHAZA sin tocar la base. Nace apagado ({@code aportaya.garantia.disolucion-por-acuerdo.habilitada}):
 * se enciende cuando los adaptadores de las cifras de sus duenos esten verificados contra los servicios reales.
 */
@Component
@ConditionalOnProperty(name = "aportaya.garantia.disolucion-por-acuerdo.habilitada", havingValue = "true")
public class ConsumidorDeAcuerdoResueltoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAcuerdoResueltoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DisolucionAprobadaPorElGrupo disolucion;

    public ConsumidorDeAcuerdoResueltoKafka(DisolucionAprobadaPorElGrupo disolucion) {
        this.disolucion = disolucion;
    }

    @KafkaListener(
            topics = "aportaya.grupos.acuerdo_resuelto",
            groupId = "${spring.application.name}-acuerdos-resueltos",
            properties = "auto.offset.reset=earliest")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AcuerdoResuelto acuerdo = leer(registro);
        var resultado = disolucion.procesar(acuerdo);
        BITACORA.info("acuerdo resuelto {} (grupo {}) -> {}", acuerdo.eventoId(), acuerdo.grupoId(), resultado);
    }

    static AcuerdoResuelto leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new AcuerdoResuelto(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    texto(cuerpo, "estado"),
                    // Los eventos anteriores a este cambio no traen `tipo`: no se ejecuta nada sin saber que es.
                    cuerpo.hasNonNull("tipo") ? cuerpo.get("tipo").asText() : "");
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
