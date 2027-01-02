package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeCorreoCambiado;
import bo.aportaya.notificaciones.aplicacion.AvisoDeCorreoCambiado.Cambio;
import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** CU-09 §6: el aviso de que se cambio el correo de una cuenta. Un mensaje ilegible va a la cola muerta. */
@Component
public class ConsumidorDeCorreoCambiadoKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDeCorreoCambiado aviso;

    public ConsumidorDeCorreoCambiadoKafka(AvisoDeCorreoCambiado aviso) {
        this.aviso = aviso;
    }

    // El tema va literal: scripts/listar_topicos.py lo lee de aca para crear el tema y su cola muerta.
    @KafkaListener(
            topics = "aportaya.identidad.aviso_de_correo_cambiado",
            groupId = "${spring.application.name}-correo-cambiado")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        aviso.registrar(uuid(cabecera(mensaje, "event_id")), leer(mensaje));
    }

    static Cambio leer(ConsumerRecord<String, String> mensaje) {
        if (!AvisoDeCorreoCambiado.TIPO_DEL_EVENTO.equals(cabecera(mensaje, "type")) || mensaje.value() == null) {
            throw new IllegalArgumentException("no es un aviso de correo cambiado");
        }
        UUID correlacion = uuid(cabecera(mensaje, "correlation_id"));
        try {
            JsonNode carga = JSON.readTree(mensaje.value());
            if (!"1".equals(texto(carga, "version"))) {
                throw new IllegalArgumentException("version no soportada");
            }
            String cifrado = texto(carga, "correoAnteriorCifrado");
            Optional<Cifrado> anterior = cifrado.isEmpty()
                    ? Optional.empty()
                    : Optional.of(new Cifrado(Integer.parseInt(texto(carga, "versionLlave")), cifrado));
            return new Cambio(uuid(texto(carga, "usuarioId")), anterior, correlacion);
        } catch (JsonProcessingException ilegible) {
            // Sin la causa: su mensaje repite la carga.
            throw new IllegalArgumentException("la carga del aviso de correo cambiado no se puede leer");
        }
    }

    private static UUID uuid(String valor) {
        return UUID.fromString(valor);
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
