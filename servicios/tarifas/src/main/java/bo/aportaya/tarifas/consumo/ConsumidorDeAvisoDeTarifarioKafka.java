package bo.aportaya.tarifas.consumo;

import bo.aportaya.tarifas.aplicacion.AvisoDeTarifario;
import bo.aportaya.tarifas.aplicacion.AvisoDeTarifario.AvisoGuardado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisoDeTarifario}. Lo que no se puede creer va a la cola muerta: el preaviso no empieza. */
@Component
public class ConsumidorDeAvisoDeTarifarioKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAvisoDeTarifarioKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDeTarifario avisos;

    public ConsumidorDeAvisoDeTarifarioKafka(AvisoDeTarifario avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(
            topics = "aportaya.notificaciones.aviso_de_tarifario_guardado",
            groupId = "${spring.application.name}-aviso-de-tarifario")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AvisoGuardado aviso = leer(registro);
        BITACORA.info("aviso del tarifario {} -> {}", aviso.tarifarioId(), avisos.anotar(aviso));
    }

    static AvisoGuardado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            var correlacion = registro.headers().lastHeader("correlation_id");
            if (cuerpo == null || !cuerpo.isObject() || correlacion == null) {
                throw new IllegalArgumentException("falta el cuerpo o la correlacion");
            }
            return new AvisoGuardado(
                    UUID.fromString(texto(cuerpo, "tarifarioId")),
                    OffsetDateTime.parse(texto(cuerpo, "guardadoEn")),
                    Integer.parseInt(texto(cuerpo, "destinatarios")),
                    Integer.parseInt(texto(cuerpo, "guardados")),
                    UUID.fromString(new String(correlacion.value(), StandardCharsets.UTF_8)));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeException ilegible) {
            throw new IllegalArgumentException("El aviso no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.path(campo).isTextual()) {
            throw new IllegalArgumentException("falta " + campo);
        }
        return cuerpo.get(campo).textValue();
    }
}
