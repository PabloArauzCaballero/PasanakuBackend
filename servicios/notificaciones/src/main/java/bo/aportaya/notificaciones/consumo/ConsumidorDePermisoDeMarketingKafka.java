package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AplicarPermisoDeMarketing;
import bo.aportaya.notificaciones.aplicacion.AplicarPermisoDeMarketing.PermisoCambiado;
import bo.aportaya.notificaciones.dominio.Canal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * CU-181 · el borde con Kafka de {@link AplicarPermisoDeMarketing}. Lo que no se puede leer se rechaza con
 * {@link IllegalArgumentException} (cola muerta): un permiso no se adivina.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.notificaciones.campanas.permiso.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDePermisoDeMarketingKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDePermisoDeMarketingKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AplicarPermisoDeMarketing permisos;

    public ConsumidorDePermisoDeMarketingKafka(AplicarPermisoDeMarketing permisos) {
        this.permisos = permisos;
    }

    @KafkaListener(
            topics = "aportaya.identidad.consentimiento_marketing_cambiado",
            groupId = "${spring.application.name}-permiso-marketing")
    public void alCambiar(ConsumerRecord<String, String> registro) {
        PermisoCambiado cambio = leer(registro);
        boolean aplicado = permisos.aplicar(cambio, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("permiso de marketing {} canal {} -> aplicado={}", cambio.eventoId(), cambio.canal(), aplicado);
    }

    static PermisoCambiado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.path("otorgado").isBoolean()) {
                throw new IllegalArgumentException("El evento no dice si la persona acepto");
            }
            return new PermisoCambiado(
                    ConsumidorDeMensajesDeChatKafka.eventoId(registro),
                    UUID.fromString(texto(cuerpo, "usuarioId")),
                    Canal.valueOf(texto(cuerpo, "canal")).name(),
                    cuerpo.get("otorgado").booleanValue(),
                    texto(cuerpo, "versionTexto"),
                    OffsetDateTime.parse(texto(cuerpo, "ocurridoEn")));
        } catch (JsonProcessingException | DateTimeException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        JsonNode v = cuerpo.path(campo);
        if (!v.isTextual() || v.asText().isBlank()) {
            throw new IllegalArgumentException("Falta el campo " + campo);
        }
        return v.asText();
    }
}
