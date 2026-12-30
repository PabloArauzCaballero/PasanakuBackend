package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeTarifarioModificado.EnPreaviso;
import bo.aportaya.notificaciones.aplicacion.RecorridoDelAvisoDeTarifario;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link RecorridoDelAvisoDeTarifario}. Apagado por omision: falta el contrato de la lista. */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.aviso-de-tarifario.habilitado", havingValue = "true")
public class ConsumidorDeTarifarioEnPreavisoKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final RecorridoDelAvisoDeTarifario recorrido;

    public ConsumidorDeTarifarioEnPreavisoKafka(RecorridoDelAvisoDeTarifario recorrido) {
        this.recorrido = recorrido;
    }

    @KafkaListener(
            topics = "aportaya.tarifas.tarifario_en_preaviso",
            groupId = "${spring.application.name}-aviso-de-tarifario")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        recorrido.recorrer(leer(registro));
    }

    static EnPreaviso leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value() == null ? "" : registro.value());
            var correlacion = registro.headers().lastHeader("correlation_id");
            if (cuerpo == null || !cuerpo.isObject() || correlacion == null) {
                throw new IllegalArgumentException("falta el cuerpo o la correlacion");
            }
            return new EnPreaviso(
                    UUID.fromString(texto(cuerpo, "tarifarioId")),
                    OffsetDateTime.parse(texto(cuerpo, "entraEnVigencia")),
                    Integer.parseInt(texto(cuerpo, "diasPreaviso")),
                    UUID.fromString(new String(correlacion.value(), StandardCharsets.UTF_8)));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeException ilegible) {
            throw new IllegalArgumentException("El tarifario en preaviso no se puede leer", ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.path(campo).isTextual()) {
            throw new IllegalArgumentException("falta " + campo);
        }
        return cuerpo.get(campo).textValue();
    }
}
