package bo.aportaya.cumplimiento.consumo;

import bo.aportaya.cumplimiento.aplicacion.AvisarSaldoMaximoSuperado;
import bo.aportaya.cumplimiento.aplicacion.AvisarSaldoMaximoSuperado.Aviso;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisarSaldoMaximoSuperado}: escucha {@code nucleo_financiero.saldo_maximo_superado}. Un mensaje
 * mal formado se RECHAZA (reintentos y cola muerta de la plataforma), nunca se da por procesado.
 */
@Component
public class ConsumidorDeSaldoMaximoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeSaldoMaximoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisarSaldoMaximoSuperado avisar;

    public ConsumidorDeSaldoMaximoKafka(AvisarSaldoMaximoSuperado avisar) {
        this.avisar = avisar;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.saldo_maximo_superado",
            groupId = "${spring.application.name}-saldo-maximo")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        Aviso aviso = leer(registro);
        avisar.recibir(aviso);
        BITACORA.debug("aviso de saldo maximo recibido (evento {})", aviso.eventoId());
    }

    static Aviso leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            return new Aviso(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    campo(cuerpo, "usuarioId"),
                    campo(cuerpo, "cuentaBilleteraId"),
                    campo(cuerpo, "transaccionId"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static UUID campo(JsonNode cuerpo, String nombre) {
        if (cuerpo == null || !cuerpo.path(nombre).isTextual()) {
            throw new IllegalArgumentException("no trae " + nombre);
        }
        return UUID.fromString(cuerpo.get(nombre).asText());
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
