package bo.aportaya.cumplimiento.consumo;

import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado;
import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.Constancia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AnotarAvisoAlAfectado} (pacto {@code notificaciones-cumplimiento-aviso-guardado.json}). El topico
 * lleva constancias de otros avisos, que se dejan pasar; una de un incidente, mal formada, se RECHAZA y queda en la cola de fallos.
 */
@Component
public class ConsumidorDeAvisosGuardadosKafka {

    static final String TIPO = "INCIDENTE_CON_TUS_DATOS";

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAvisosGuardadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000055");

    private final AnotarAvisoAlAfectado anotar;

    public ConsumidorDeAvisosGuardadosKafka(AnotarAvisoAlAfectado anotar) {
        this.anotar = anotar;
    }

    // `earliest`: lo publicado antes del primer arranque de este grupo tambien cuenta. Releer es seguro.
    @KafkaListener(
            topics = "aportaya.notificaciones.aviso_guardado",
            groupId = "${spring.application.name}-avisos-guardados",
            properties = "auto.offset.reset=earliest")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        leer(mensaje).ifPresent(constancia -> {
            var ctx = ContextoSesion.deSistema(
                    PROCESO,
                    new Traza(
                            UUID.fromString(cabecera(mensaje, "correlation_id")).toString()));
            BITACORA.info("incidente {} -> {}", constancia.incidenteId(), anotar.anotar(constancia, ctx));
        });
    }

    /** Vacio: es la constancia de otra cosa. */
    static Optional<Constancia> leer(ConsumerRecord<String, String> mensaje) {
        try {
            JsonNode cuerpo = JSON.readTree(mensaje.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            if (!TIPO.equals(texto(cuerpo, "tipo"))) {
                return Optional.empty();
            }
            return Optional.of(new Constancia(
                    UUID.fromString(cabecera(mensaje, "event_id")),
                    UUID.fromString(texto(cuerpo, "referenciaId")),
                    UUID.fromString(texto(cuerpo, "usuarioId")),
                    OffsetDateTime.parse(texto(cuerpo, "guardadoEn"))));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        var h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
