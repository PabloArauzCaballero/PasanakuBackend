package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * CU-245 · lo que falta saber antes de cobrar: quienes representan al negocio que debe ({@code publicidad}) y desde cuando
 * le quedo guardado el aviso a cada quien ({@code notificaciones}). Un mensaje mal formado se RECHAZA.
 */
@Component
public class ConsumidorDeAvisosDeRestitucionKafka {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> TIPOS = Set.of("RESTITUCION_HABILITADA", "RESTITUCION_DE_NEGOCIO_HABILITADA");

    private final ReclamosDeRestitucion reclamos;

    public ConsumidorDeAvisosDeRestitucionKafka(ReclamosDeRestitucion reclamos) {
        this.reclamos = reclamos;
    }

    @KafkaListener(
            topics = "aportaya.notificaciones.aviso_guardado",
            groupId = "${spring.application.name}-avisos-de-restitucion")
    public void alGuardarse(ConsumerRecord<String, String> registro) {
        JsonNode c = cuerpo(registro);
        if (!TIPOS.contains(c.path("tipo").asText())) {
            return; // es la constancia de otro aviso
        }
        try {
            reclamos.avisoGuardado(
                    uuid(c, "referenciaId"),
                    uuid(c, "usuarioId"),
                    OffsetDateTime.parse(c.path("guardadoEn").asText()),
                    OffsetDateTime.parse(c.path("fechaLimite").asText()),
                    traza(registro));
        } catch (DateTimeException ilegible) {
            throw new IllegalArgumentException("La constancia no trae sus fechas", ilegible);
        }
    }

    @KafkaListener(
            topics = "aportaya.publicidad.restitucion_de_negocio_por_avisar",
            groupId = "${spring.application.name}-representantes-de-restitucion")
    public void alSaberQuienes(ConsumerRecord<String, String> registro) {
        JsonNode c = cuerpo(registro);
        List<UUID> personas = new ArrayList<>();
        c.path("destinatariosDelNegocio").forEach(p -> personas.add(UUID.fromString(p.asText())));
        if (personas.isEmpty()) {
            throw new IllegalArgumentException("El evento no trae a quien avisar");
        }
        reclamos.representantesDelNegocio(uuid(c, "referenciaId"), uuid(c, "socioId"), personas, traza(registro));
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode c = JSON.readTree(registro.value());
            if (c == null || !c.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return c;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static UUID uuid(JsonNode c, String campo) {
        return UUID.fromString(c.path(campo).asText());
    }

    private static Traza traza(ConsumerRecord<String, String> registro) {
        Header h = registro.headers().lastHeader("correlation_id");
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera correlation_id");
        }
        return new Traza(new String(h.value(), StandardCharsets.UTF_8));
    }
}
