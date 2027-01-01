package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAdmisionResuelta;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisoDeAdmisionResuelta}: la resolucion de backoffice y el camino directo. */
@Component
public class ConsumidorDeAdmisionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAdmisionesKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDeAdmisionResuelta aviso;

    public ConsumidorDeAdmisionesKafka(AvisoDeAdmisionResuelta aviso) {
        this.aviso = aviso;
    }

    @KafkaListener(
            topics = "aportaya.grupos.admision_resuelta",
            groupId = "${spring.application.name}-admision-resuelta")
    public void resuelta(ConsumerRecord<String, String> registro) {
        var cuerpo = leer(registro);
        String resultado = cuerpo.path("resultado").asText();
        if (!"ACEPTAR".equals(resultado) && !"RECHAZAR".equals(resultado)) {
            throw new IllegalArgumentException("Resultado de admision desconocido.");
        }
        avisar(registro, cuerpo, "ACEPTAR".equals(resultado));
    }

    @KafkaListener(topics = "aportaya.grupos.ingreso_aceptado", groupId = "${spring.application.name}-ingreso-aceptado")
    public void aceptado(ConsumerRecord<String, String> registro) {
        avisar(registro, leer(registro), true);
    }

    @KafkaListener(
            topics = "aportaya.grupos.ingreso_rechazado",
            groupId = "${spring.application.name}-ingreso-rechazado")
    public void rechazado(ConsumerRecord<String, String> registro) {
        avisar(registro, leer(registro), false);
    }

    private void avisar(ConsumerRecord<String, String> registro, JsonNode cuerpo, boolean aceptada) {
        // Los eventos publicados antes de llevar la persona y el nombre del grupo no alcanzan para avisar: se dejan
        // pasar.
        if (!cuerpo.hasNonNull("usuarioId") || !cuerpo.hasNonNull("grupoNombre")) {
            BITACORA.warn("{} sin usuarioId o grupoNombre: no se avisa", registro.topic());
            return;
        }
        aviso.avisar(
                UUID.fromString(cabecera(registro, "event_id")),
                cuerpo.path("grupoNombre").asText(),
                UUID.fromString(cuerpo.path("usuarioId").asText()),
                aceptada,
                UUID.fromString(cabecera(registro, "correlation_id")));
    }

    private static JsonNode leer(ConsumerRecord<String, String> registro) {
        try {
            return JSON.readTree(registro.value());
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer.", ilegible);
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
