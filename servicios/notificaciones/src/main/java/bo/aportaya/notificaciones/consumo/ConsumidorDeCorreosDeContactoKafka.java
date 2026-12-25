package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.VincularCorreo;
import bo.aportaya.notificaciones.aplicacion.VincularCorreo.Contacto;
import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link VincularCorreo}. Sin {@code CONTACTO_LLAVES} no escucha: los mensajes quedan en el tema y
 * se leen desde el principio el dia que la llave este cargada. Un sobre o una carga ajena se RECHAZA (cola muerta).
 */
@Component
@ConditionalOnExpression("!'${aportaya.contacto.llaves:}'.isBlank()")
public class ConsumidorDeCorreosDeContactoKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final VincularCorreo vincular;

    public ConsumidorDeCorreosDeContactoKafka(VincularCorreo vincular) {
        this.vincular = vincular;
    }

    // El tema va literal: scripts/listar_topicos.py lo lee de aca para crear el tema y su cola muerta.
    @KafkaListener(
            topics = "aportaya.identidad.correo_de_contacto_actualizado",
            groupId = "${spring.application.name}-correos-de-contacto")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        vincular.registrar(uuid(cabecera(mensaje, "event_id"), "event_id"), leer(mensaje));
    }

    static Contacto leer(ConsumerRecord<String, String> mensaje) {
        if (!VincularCorreo.TIPO_DEL_EVENTO.equals(cabecera(mensaje, "type")) || mensaje.value() == null) {
            throw new IllegalArgumentException("no es un evento de correo de contacto");
        }
        UUID correlacion = uuid(cabecera(mensaje, "correlation_id"), "correlation_id");
        try {
            JsonNode carga = JSON.readTree(mensaje.value());
            if (!"1".equals(texto(carga, "version"))) {
                throw new IllegalArgumentException("version no soportada");
            }
            return new Contacto(
                    uuid(texto(carga, "usuarioId"), "usuarioId"),
                    sobre(texto(carga, "correoCifrado"), texto(carga, "versionLlave")),
                    OffsetDateTime.parse(texto(carga, "vigenteDesde")),
                    correlacion);
        } catch (JsonProcessingException | DateTimeException ilegible) {
            // Sin la causa: su mensaje repite la carga.
            throw new IllegalArgumentException("la carga del correo de contacto no se puede leer");
        }
    }

    private static Optional<Cifrado> sobre(String texto, String version) {
        if (texto.isEmpty()) {
            return Optional.empty();
        }
        if (!version.matches("[1-9][0-9]{0,3}")) {
            throw new IllegalArgumentException("versionLlave no es valida");
        }
        return Optional.of(new Cifrado(Integer.parseInt(version), texto));
    }

    private static UUID uuid(String valor, String campo) {
        try {
            return UUID.fromString(valor);
        } catch (IllegalArgumentException ilegible) {
            throw new IllegalArgumentException(campo + " no es un identificador valido", ilegible);
        }
    }

    private static String texto(JsonNode carga, String campo) {
        JsonNode valor = carga.path(campo);
        if (!valor.isTextual()) {
            throw new IllegalArgumentException("falta el campo " + campo);
        }
        return valor.asText();
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
