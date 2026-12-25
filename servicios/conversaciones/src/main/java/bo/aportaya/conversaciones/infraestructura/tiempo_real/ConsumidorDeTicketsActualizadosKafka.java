package bo.aportaya.conversaciones.infraestructura.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte.Novedad;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El aviso de soporte entre replicas (ADR-075 §3), igual que el del chat: cada replica con su grupo y desde el final.
 * Repetido es inocuo (se descarta por version) y perdido tambien: al reconectar, el cliente pide desde su secuencia.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.conversaciones.tiempo-real.fan-out.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeTicketsActualizadosKafka {

    static final String TEMA = "aportaya.conversaciones.ticket_actualizado";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DifusionDeSoporte difusion;

    public ConsumidorDeTicketsActualizadosKafka(DifusionDeSoporte difusion) {
        this.difusion = difusion;
    }

    @KafkaListener(
            topics = "aportaya.conversaciones.ticket_actualizado", // literal: scripts/listar_topicos.py crea su DLT
            groupId = "conversaciones-soporte-${aportaya.conversaciones.tiempo-real.instancia:${HOSTNAME:local}}",
            properties = {"auto.offset.reset=latest"})
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        difusion.alActualizarse(leer(mensaje.value()));
    }

    static Novedad leer(String carga) {
        if (carga == null) {
            throw new IllegalArgumentException("ticket_actualizado sin carga");
        }
        try {
            JsonNode n = JSON.readTree(carga);
            return new Novedad(
                    UUID.fromString(n.path("ticketId").asText()),
                    UUID.fromString(n.path("personaId").asText()),
                    n.path("secuencia").asLong(),
                    n.path("version").asLong(),
                    // Solo un "true" explicito llega a la persona: ante la duda, es interno.
                    "true".equals(n.path("visibleParaPersona").asText()));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("ticket_actualizado ilegible", ilegible);
        }
    }
}
