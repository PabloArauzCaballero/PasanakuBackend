package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo;
import bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo.AtrasoDesestimado;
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
 * El borde con Kafka de {@link QuitarRecargoPorDescargo}: escucha {@code garantia.atraso_desestimado} (pacto
 * {@code contratos/pactos/garantia-aportes-atraso-desestimado.json}). Lo que venga incompleto se RECHAZA y queda en la cola de
 * fallos: ignorarlo le seguiria cobrando el recargo a quien le dieron la razon. Sin interruptor, por lo mismo.
 */
@Component
public class ConsumidorDeAtrasosDesestimadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAtrasosDesestimadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final QuitarRecargoPorDescargo recargos;

    public ConsumidorDeAtrasosDesestimadosKafka(QuitarRecargoPorDescargo recargos) {
        this.recargos = recargos;
    }

    @KafkaListener(
            topics = "aportaya.garantia.atraso_desestimado",
            groupId = "${spring.application.name}-atraso-desestimado")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AtrasoDesestimado atraso = leer(registro);
        var salida = recargos.procesar(atraso);
        // Identificadores y conteos, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "atraso desestimado de la cuota {} -> {} ({} recargo(s))",
                atraso.obligacionId(),
                salida.nuevo() ? "APLICADO" : "DUPLICADO",
                salida.recargos());
    }

    static AtrasoDesestimado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new AtrasoDesestimado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    uuid(cuerpo, "obligacionId"),
                    uuid(cuerpo, "usuarioId"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        if (!cuerpo.path(campo).isTextual()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return UUID.fromString(cuerpo.get(campo).asText());
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
