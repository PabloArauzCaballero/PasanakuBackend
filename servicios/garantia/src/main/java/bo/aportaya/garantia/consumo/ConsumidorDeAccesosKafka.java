package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.RegistrarCambioDeAcceso;
import bo.aportaya.garantia.dominio.CambioDeAcceso;
import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link RegistrarCambioDeAcceso}: escucha {@code identidad.cuenta_restringida} (pacto
 * {@code contratos/pactos/identidad-garantia-cuenta-restringida.json}). Uno mal formado se RECHAZA: perderlo dejaria correr
 * el plazo de quien no puede entrar a su cuenta.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.garantia.consumo-de-accesos.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeAccesosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAccesosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RegistrarCambioDeAcceso registro;

    public ConsumidorDeAccesosKafka(RegistrarCambioDeAcceso registro) {
        this.registro = registro;
    }

    // `earliest`: un bloqueo publicado antes del primer arranque de este grupo tambien frena el plazo. Releer es
    // seguro.
    @KafkaListener(
            topics = "aportaya.identidad.cuenta_restringida",
            groupId = "${spring.application.name}-cambios-de-acceso",
            properties = "auto.offset.reset=earliest")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        CambioDeAcceso cambio = leer(mensaje);
        BITACORA.info("cambio de acceso a {} -> {}", cambio.acceso(), registro.registrar(cambio));
    }

    static CambioDeAcceso leer(ConsumerRecord<String, String> mensaje) {
        try {
            JsonNode cuerpo = JSON.readTree(mensaje.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new CambioDeAcceso(
                    UUID.fromString(cabecera(mensaje, "event_id")),
                    UUID.fromString(cabecera(mensaje, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "usuarioId")),
                    Acceso.valueOf(texto(cuerpo, "acceso")),
                    OffsetDateTime.parse(texto(cuerpo, "desde")));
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
