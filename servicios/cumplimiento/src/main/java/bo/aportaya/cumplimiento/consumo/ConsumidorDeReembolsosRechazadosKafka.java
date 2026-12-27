package bo.aportaya.cumplimiento.consumo;

import bo.aportaya.cumplimiento.aplicacion.AbrirTareaDeReclamo;
import bo.aportaya.cumplimiento.aplicacion.AbrirTareaDeReclamo.DevolucionRechazada;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El reembolso de una cuota que se rechazo, cuando se habia pedido desde un reclamo: la misma tarea que la devolucion de una
 * comision (R-CON-09). Los pedidos desde un caso de soporte los atiende {@code conversaciones}. Un mensaje mal formado se rechaza.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.cumplimiento.consumo-de-reembolsos-rechazados.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeReembolsosRechazadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReembolsosRechazadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AbrirTareaDeReclamo tareas;

    public ConsumidorDeReembolsosRechazadosKafka(AbrirTareaDeReclamo tareas) {
        this.tareas = tareas;
    }

    @KafkaListener(
            topics = "aportaya.aportes.reembolso_rechazado",
            groupId = "${spring.application.name}-reembolsos-rechazados")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        leer(registro).ifPresent(e -> {
            boolean nueva = tareas.abrir(e);
            BITACORA.info(
                    "reembolso rechazado {} del reclamo {}: tarea nueva={}", e.devolucionId(), e.reclamoId(), nueva);
        });
    }

    /** Vacio si vino de un caso que no es un reclamo. */
    static Optional<DevolucionRechazada> leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode c = JSON.readTree(registro.value());
            if (c == null || !c.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            if (!"RECLAMO".equals(texto(c, "origenClase"))) {
                return Optional.empty();
            }
            return Optional.of(new DevolucionRechazada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(c, "reembolsoId")),
                    UUID.fromString(texto(c, "origenId")),
                    texto(c, "motivo"),
                    "true".equals(texto(c, "retirada")),
                    UUID.fromString(texto(c, "rechazadaPor")),
                    OffsetDateTime.parse(texto(c, "rechazadaEn")),
                    "REEMBOLSO"));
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
