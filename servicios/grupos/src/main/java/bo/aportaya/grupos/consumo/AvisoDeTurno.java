package bo.aportaya.grupos.consumo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.function.Function;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;

/** La lectura estricta de los avisos de {@code entregas} sobre un turno: lo que falta o no se entiende se rechaza, no se supone. */
record AvisoDeTurno(UUID eventoId, UUID correlationId, JsonNode cuerpo) {

    private static final ObjectMapper JSON = new ObjectMapper();

    static <T> T leer(ConsumerRecord<String, String> registro, Function<AvisoDeTurno, T> armar) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return armar.apply(new AvisoDeTurno(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    cuerpo));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeParseException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    UUID uuid(String campo) {
        return UUID.fromString(texto(campo));
    }

    OffsetDateTime momento(String campo) {
        return OffsetDateTime.parse(texto(campo));
    }

    private String texto(String campo) {
        if (!cuerpo.hasNonNull(campo)) {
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
