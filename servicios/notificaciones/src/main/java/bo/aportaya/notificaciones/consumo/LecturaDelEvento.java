package bo.aportaya.notificaciones.consumo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/** Lectura estricta de un evento: lo que falta o no se puede leer es {@link IllegalArgumentException}. */
final class LecturaDelEvento {

    private static final ObjectMapper JSON = new ObjectMapper();

    private LecturaDelEvento() {}

    static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    static UUID eventoId(ConsumerRecord<String, String> registro) {
        return UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id"));
    }

    static BigDecimal monto(JsonNode cuerpo) {
        try {
            BigDecimal monto = new BigDecimal(texto(cuerpo, "monto"));
            if (monto.signum() < 0 || monto.scale() > 2) {
                throw new IllegalArgumentException("El importe del desembolso no es un monto valido");
            }
            return monto;
        } catch (ArithmeticException ilegible) {
            throw new IllegalArgumentException("El importe del desembolso no se puede leer", ilegible);
        }
    }

    static String texto(JsonNode cuerpo, String campo) {
        if (cuerpo == null
                || !cuerpo.hasNonNull(campo)
                || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }
}
