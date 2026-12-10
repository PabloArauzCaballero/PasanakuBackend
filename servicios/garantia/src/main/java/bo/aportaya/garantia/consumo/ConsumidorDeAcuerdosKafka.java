package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdo.AcuerdoResuelto;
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
 * El borde con Kafka de {@link DisolucionPorAcuerdo}: escucha {@code grupos.acuerdo_resuelto}. Casi ningun acuerdo es una
 * disolucion; los demas pasan sin escribir nada. Un mensaje mal formado se RECHAZA.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.garantia.consumo-de-acuerdos.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeAcuerdosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAcuerdosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DisolucionPorAcuerdo disolucion;

    public ConsumidorDeAcuerdosKafka(DisolucionPorAcuerdo disolucion) {
        this.disolucion = disolucion;
    }

    @KafkaListener(topics = "aportaya.grupos.acuerdo_resuelto", groupId = "${spring.application.name}-acuerdos")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AcuerdoResuelto acuerdo = leer(registro);
        var resultado = disolucion.ejecutar(acuerdo);
        if (resultado != DisolucionPorAcuerdo.Resultado.NO_APLICA) {
            BITACORA.info("acuerdo {} del grupo {} -> {}", acuerdo.eventoId(), acuerdo.grupoId(), resultado);
        }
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
                    // El tipo es nuevo en el contrato: un evento anterior no lo trae y no es una disolucion.
                    cuerpo.hasNonNull("tipo") ? cuerpo.get("tipo").asText() : null,
                    texto(cuerpo, "estado"));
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
