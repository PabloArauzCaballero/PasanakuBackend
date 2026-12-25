package bo.aportaya.cumplimiento.consumo;

import bo.aportaya.cumplimiento.aplicacion.CU03AvisoDePep;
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
 * El borde con Kafka de {@link CU03AvisoDePep}: escucha {@code kyc.verificacion_requiere_cumplimiento}
 * ({verificacionId, usuarioId, motivo}). No decide nada. Un sobre ilegible o con un motivo que no es {@code PEP} ni {@code PEP_SIN_CONFIRMAR} se rechaza
 * con excepcion (reintento y cola muerta de la plataforma) y no queda marcado como consumido.
 */
@Component
public class ConsumidorDeVerificacionesPepKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeVerificacionesPepKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CU03AvisoDePep aviso;

    public ConsumidorDeVerificacionesPepKafka(CU03AvisoDePep aviso) {
        this.aviso = aviso;
    }

    @KafkaListener(
            topics = "aportaya.kyc.verificacion_requiere_cumplimiento",
            groupId = "${spring.application.name}-verificaciones-pep")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. */
    public CU03AvisoDePep.Desenlace procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("verificacion_requiere_cumplimiento ilegible", ilegible);
        }
        // Un motivo fuera del enumerado lanza, igual que un identificador mal formado.
        var motivo = CU03AvisoDePep.Motivo.valueOf(e.path("motivo").asText());
        var desenlace = aviso.aplicar(
                eventoId,
                correlationId,
                UUID.fromString(e.path("verificacionId").asText()),
                UUID.fromString(e.path("usuarioId").asText()),
                motivo);
        // Identificadores y resultados, nunca datos de personas (regla 90.2).
        BITACORA.info(
                "verificacion PEP {} (evento {}) -> {}",
                e.path("verificacionId").asText(),
                eventoId,
                desenlace);
        return desenlace;
    }

    private static UUID cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
