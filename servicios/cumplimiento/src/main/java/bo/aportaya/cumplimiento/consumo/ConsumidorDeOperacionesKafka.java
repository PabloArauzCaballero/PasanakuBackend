package bo.aportaya.cumplimiento.consumo;

import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif;
import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif.AvisoDeOperacion;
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
 * El borde con Kafka de {@link RecibirOperacionUif}: escucha {@code nucleo_financiero.transaccion_aplicada}. Un mensaje mal
 * formado se RECHAZA (reintentos y cola muerta de la plataforma), nunca se da por procesado.
 *
 * <p>La bitacora dice que transaccion llego y nada del resultado: si genero un formulario lo sabe solo quien lee la tabla
 * con su permiso (deber de reserva).
 */
@Component
@ConditionalOnProperty(
        name = "cumplimiento.umbrales-uif.consumo.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeOperacionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeOperacionesKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RecibirOperacionUif recibir;

    public ConsumidorDeOperacionesKafka(RecibirOperacionUif recibir) {
        this.recibir = recibir;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.transaccion_aplicada",
            groupId = "${spring.application.name}-operaciones")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AvisoDeOperacion aviso = leer(registro);
        recibir.recibir(aviso);
        BITACORA.debug("operacion {} recibida (evento {})", aviso.transaccionId(), aviso.eventoId());
    }

    static AvisoDeOperacion leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.path("transaccionId").isTextual()) {
                throw new IllegalArgumentException("no trae transaccionId");
            }
            return new AvisoDeOperacion(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(cuerpo.get("transaccionId").asText()));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
