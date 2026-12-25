package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.Arrays;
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
 * El borde con Kafka de {@link RegistrarAvisoGuardado}: escucha {@code notificaciones.aviso_guardado} (pacto
 * {@code contratos/pactos/notificaciones-garantia-aviso-guardado.json}). Los avisos que no hacen correr un plazo del
 * expediente se dejan pasar; uno que si, mal formado, se RECHAZA: perderlo deja el plazo sin empezar.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.garantia.consumo-de-avisos-guardados.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeAvisosGuardadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAvisosGuardadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RegistrarAvisoGuardado registro;

    public ConsumidorDeAvisosGuardadosKafka(RegistrarAvisoGuardado registro) {
        this.registro = registro;
    }

    // `earliest`: una constancia publicada antes del primer arranque de este grupo tambien cuenta. Releer es seguro.
    @KafkaListener(
            topics = "aportaya.notificaciones.aviso_guardado",
            groupId = "${spring.application.name}-avisos-guardados",
            properties = "auto.offset.reset=earliest")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        leer(mensaje).ifPresent(aviso -> {
            var resultado = registro.registrar(aviso);
            BITACORA.info("aviso {} del expediente {} -> {}", aviso.tipo(), aviso.expedienteId(), resultado);
        });
    }

    /** Vacio: es un aviso de otra cosa. */
    static Optional<AvisoGuardado> leer(ConsumerRecord<String, String> mensaje) {
        try {
            JsonNode cuerpo = JSON.readTree(mensaje.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            String nombre = texto(cuerpo, "tipo");
            var tipo = Arrays.stream(AvisoGuardado.Tipo.values())
                    .filter(t -> t.name().equals(nombre))
                    .findFirst();
            if (tipo.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new AvisoGuardado(
                    UUID.fromString(cabecera(mensaje, "event_id")),
                    UUID.fromString(cabecera(mensaje, "correlation_id")),
                    tipo.get(),
                    UUID.fromString(texto(cuerpo, "referenciaId")),
                    UUID.fromString(texto(cuerpo, "usuarioId")),
                    OffsetDateTime.parse(texto(cuerpo, "guardadoEn")),
                    cuerpo.hasNonNull("fechaLimite")
                            ? Optional.of(OffsetDateTime.parse(texto(cuerpo, "fechaLimite")))
                            : Optional.empty()));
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

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
