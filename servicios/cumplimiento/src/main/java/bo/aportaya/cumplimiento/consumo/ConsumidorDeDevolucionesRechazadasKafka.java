package bo.aportaya.cumplimiento.consumo;

import bo.aportaya.cumplimiento.aplicacion.AbrirTareaDeReclamo;
import bo.aportaya.cumplimiento.aplicacion.AbrirTareaDeReclamo.DevolucionRechazada;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AbrirTareaDeReclamo}. Un mensaje mal formado se rechaza: no se adivina ningun dato. */
@Component
@ConditionalOnProperty(
        name = "aportaya.cumplimiento.consumo-de-devoluciones-rechazadas.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeDevolucionesRechazadasKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeDevolucionesRechazadasKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AbrirTareaDeReclamo tareas;

    public ConsumidorDeDevolucionesRechazadasKafka(AbrirTareaDeReclamo tareas) {
        this.tareas = tareas;
    }

    @KafkaListener(
            topics = "aportaya.tarifas.devolucion_rechazada",
            groupId = "${spring.application.name}-devoluciones-rechazadas")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var e = leer(registro);
        boolean nueva = tareas.abrir(e);
        BITACORA.info("devolucion rechazada {} del reclamo {}: tarea nueva={}", e.devolucionId(), e.reclamoId(), nueva);
    }

    static DevolucionRechazada leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode c = JSON.readTree(registro.value());
            if (c == null || !c.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new DevolucionRechazada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(c, "devolucionId")),
                    UUID.fromString(texto(c, "reclamoId")),
                    texto(c, "motivo"),
                    "true".equals(texto(c, "retirada")),
                    UUID.fromString(texto(c, "rechazadaPor")),
                    OffsetDateTime.parse(texto(c, "rechazadaEn")));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeException ilegible) {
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
