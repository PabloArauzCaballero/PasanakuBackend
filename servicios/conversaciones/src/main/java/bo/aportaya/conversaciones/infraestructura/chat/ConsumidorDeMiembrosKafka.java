package bo.aportaya.conversaciones.infraestructura.chat;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Alimenta la replica {@code miembro_socio_chat} con {@code publicidad.miembro_de_socio_actualizado} (ADR-070 §2, CU-145):
 * sin el, ningun negocio ve su bandeja. Idempotente y a prueba de desorden por la {@code version}: solo pisa una mayor.
 * Lee desde el principio del tema la primera vez. Un sobre ilegible se rechaza y va a la cola muerta;
 * con la base caida se reintenta sin tope ({@link ReintentoDeMiembros}).
 */
@Component
public class ConsumidorDeMiembrosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeMiembrosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    static final String TEMA = "aportaya.publicidad.miembro_de_socio_actualizado";

    private final MiembrosDelSocioPorReplica miembros;
    private final Reloj reloj;

    public ConsumidorDeMiembrosKafka(MiembrosDelSocioPorReplica miembros, Reloj reloj) {
        this.miembros = miembros;
        this.reloj = reloj;
    }

    @KafkaListener(
            // El texto y no una constante: scripts/listar_topicos.py lee este literal para crear tambien su .DLT.
            topics = "aportaya.publicidad.miembro_de_socio_actualizado",
            groupId = "conversaciones-miembros-de-socio",
            properties = {"auto.offset.reset=earliest"})
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si cambio la replica. */
    public boolean procesar(String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo == null ? "" : cuerpo);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("miembro_de_socio_actualizado ilegible", ilegible);
        }
        if (!e.path("activo").isBoolean() || !e.path("version").isIntegralNumber()) {
            throw new IllegalArgumentException("miembro_de_socio_actualizado sin activo o version");
        }
        UUID socio = UUID.fromString(e.path("socioId").asText());
        boolean cambio = miembros.aplicar(
                socio,
                UUID.fromString(e.path("usuarioId").asText()),
                RolDeSocio.valueOf(e.path("rol").asText()),
                e.path("activo").asBoolean(),
                e.path("version").asLong(),
                reloj.ahora().atOffset(ZoneOffset.UTC));
        BITACORA.info(
                "miembro del socio {} version {} -> {}",
                socio,
                e.path("version").asLong(),
                cambio);
        return cambio;
    }
}
