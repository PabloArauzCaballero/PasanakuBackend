package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas.Alarma;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAlarmas.Aviso;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisoDeAlarmas} (condicion 173). Un mensaje sin sobre completo, de otro tipo o con una carga que
 * no es la v1 se RECHAZA: adivinarla es avisar mal.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.notificaciones.aviso-de-alarmas.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeAvisosDeAlarmasKafka {

    static final String TEMA = "aportaya." + AvisoDeAlarmas.TIPO_DEL_EVENTO;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDeAlarmas avisos;

    public ConsumidorDeAvisosDeAlarmasKafka(AvisoDeAlarmas avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(topics = TEMA, groupId = "${spring.application.name}-avisos-de-alarmas")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        avisos.registrar(UUID.fromString(cabecera(mensaje, "event_id")), leer(mensaje));
    }

    static Aviso leer(ConsumerRecord<String, String> mensaje) {
        if (!AvisoDeAlarmas.TIPO_DEL_EVENTO.equals(cabecera(mensaje, "type"))) {
            throw new IllegalArgumentException("tipo inesperado");
        }
        UUID correlacion = UUID.fromString(cabecera(mensaje, "correlation_id"));
        try {
            JsonNode carga = JSON.readTree(mensaje.value() == null ? "" : mensaje.value());
            if (!"1".equals(carga.path("version").asText())) {
                throw new IllegalArgumentException("version del aviso no soportada");
            }
            List<UUID> destinatarios = new ArrayList<>();
            carga.path("destinatarios").forEach(d -> destinatarios.add(UUID.fromString(d.asText())));
            List<Alarma> alarmas = new ArrayList<>();
            carga.path("alarmas")
                    .forEach(a -> alarmas.add(new Alarma(
                            a.path("codigo").asText(),
                            a.path("situacion").asText(),
                            a.path("prueba").asBoolean(false))));
            return new Aviso(alarmas, destinatarios, correlacion);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El aviso de alarmas no es JSON", ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
