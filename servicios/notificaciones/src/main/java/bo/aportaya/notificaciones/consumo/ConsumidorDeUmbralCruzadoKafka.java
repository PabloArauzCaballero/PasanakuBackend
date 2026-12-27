package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeUmbralCruzado;
import bo.aportaya.notificaciones.aplicacion.AvisoDeUmbralCruzado.Aviso;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisoDeUmbralCruzado}. Un mensaje sin sobre completo o que no es la v1 se rechaza. */
@Component
public class ConsumidorDeUmbralCruzadoKafka {

    static final String TEMA = "aportaya." + AvisoDeUmbralCruzado.TIPO_DEL_EVENTO;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDeUmbralCruzado avisos;

    public ConsumidorDeUmbralCruzadoKafka(AvisoDeUmbralCruzado avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(topics = TEMA, groupId = "${spring.application.name}-avisos-de-umbral")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        avisos.registrar(UUID.fromString(cabecera(mensaje, "event_id")), leer(mensaje));
    }

    static Aviso leer(ConsumerRecord<String, String> mensaje) {
        UUID correlacion = UUID.fromString(cabecera(mensaje, "correlation_id"));
        try {
            JsonNode carga = JSON.readTree(mensaje.value() == null ? "" : mensaje.value());
            if (!"1".equals(carga.path("version").asText())) {
                throw new IllegalArgumentException("version del aviso no soportada");
            }
            return new Aviso(
                    UUID.fromString(carga.path("personaId").asText()),
                    carga.path("codigo").asText(),
                    carga.path("nombre").asText(),
                    requiere(carga),
                    correlacion);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El aviso de umbral no es JSON", ilegible);
        }
    }

    private static List<String> requiere(JsonNode carga) {
        JsonNode lista = carga.path("requiereAlguno");
        if (!lista.isArray()) {
            throw new IllegalArgumentException("El aviso no dice con que permisos se ve el indicador");
        }
        var codigos = new ArrayList<String>();
        lista.forEach(c -> codigos.add(c.asText()));
        return codigos;
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
