package bo.aportaya.conversaciones.infraestructura.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionEnVivo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Fan-out del canal en vivo entre replicas (CU-153, ADR-071 §4): CADA replica escucha
 * {@code aportaya.conversaciones.evento_publicado} con su propio grupo ({@code conversaciones-tiempo-real-<instancia>})
 * y desde el final, porque lo que importa es avisar a los sockets abiertos AHORA; lo anterior lo completa la
 * reanudacion desde el feed de la base. Un mensaje perdido no pierde nada: el siguiente evento de la conversacion
 * hace que el socket rellene el hueco desde el feed.
 *
 * <p>Idempotente sin marca en la base: entregar dos veces la misma version es inocuo (el socket descarta lo que ya
 * envio y el cliente descarta {@code version <= local}). No lleva contenido: el payload son identificadores.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.conversaciones.tiempo-real.fan-out.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeEventosPublicadosKafka {

    static final String TEMA = "aportaya.conversaciones.evento_publicado";
    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeEventosPublicadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DifusionEnVivo difusion;

    public ConsumidorDeEventosPublicadosKafka(DifusionEnVivo difusion) {
        this.difusion = difusion;
    }

    @KafkaListener(
            topics = "aportaya.conversaciones.evento_publicado", // literal: scripts/listar_topicos.py crea su DLT
            groupId = "conversaciones-tiempo-real-${aportaya.conversaciones.tiempo-real.instancia:${HOSTNAME:local}}",
            properties = {"auto.offset.reset=latest"})
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        Aviso aviso = leer(mensaje);
        String correlacion = cabecera(mensaje, "correlation_id");
        if (correlacion != null) {
            MDC.put("correlationId", correlacion);
        }
        try {
            difusion.alPublicarse(aviso.conversacionId(), aviso.version(), aviso.clienteId(), aviso.socioId());
            BITACORA.debug("evento {} v{} difundido", aviso.conversacionId(), aviso.version());
        } finally {
            MDC.remove("correlationId");
        }
    }

    static Aviso leer(ConsumerRecord<String, String> mensaje) {
        if (mensaje.value() == null) {
            throw new IllegalArgumentException("evento_publicado sin carga");
        }
        try {
            JsonNode carga = JSON.readTree(mensaje.value());
            return new Aviso(
                    UUID.fromString(carga.path("conversacionId").asText()),
                    carga.path("version").asLong(),
                    uuidOpcional(carga, "clienteId"),
                    uuidOpcional(carga, "socioId"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("evento_publicado ilegible", ilegible);
        }
    }

    private static UUID uuidOpcional(JsonNode carga, String campo) {
        JsonNode v = carga.get(campo);
        return v == null || !v.isTextual() ? null : UUID.fromString(v.asText());
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        return h == null || h.value() == null ? null : new String(h.value(), StandardCharsets.UTF_8);
    }

    record Aviso(UUID conversacionId, long version, UUID clienteId, UUID socioId) {}
}
