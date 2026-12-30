package bo.aportaya.conversaciones.infraestructura.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.AnotarReembolsoRechazado;
import bo.aportaya.conversaciones.aplicacion.soporte.AnotarReembolsoRechazado.Rechazo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AnotarReembolsoRechazado}. Los que vinieron de un reclamo los atiende {@code cumplimiento}. */
@Component
@ConditionalOnProperty(
        name = "aportaya.conversaciones.consumo-de-reembolsos-rechazados.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeReembolsosRechazadosKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final AnotarReembolsoRechazado notas;

    public ConsumidorDeReembolsosRechazadosKafka(AnotarReembolsoRechazado notas) {
        this.notas = notas;
    }

    @KafkaListener(
            topics = "aportaya.aportes.reembolso_rechazado", // literal: scripts/listar_topicos.py crea su DLT
            groupId = "conversaciones-reembolsos-rechazados",
            properties = {"auto.offset.reset=earliest"})
    public void alRecibir(ConsumerRecord<String, String> registro) {
        leer(registro).ifPresent(notas::anotar);
    }

    static Optional<Rechazo> leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode c = JSON.readTree(registro.value());
            if (c == null || !c.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            if (!"TICKET".equals(texto(c, "origenClase"))) {
                return Optional.empty();
            }
            return Optional.of(new Rechazo(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(c, "reembolsoId")),
                    UUID.fromString(texto(c, "origenId")),
                    "true".equals(texto(c, "retirada")),
                    UUID.fromString(texto(c, "rechazadaPor"))));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("reembolso_rechazado ilegible: " + ilegible.getMessage(), ilegible);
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
