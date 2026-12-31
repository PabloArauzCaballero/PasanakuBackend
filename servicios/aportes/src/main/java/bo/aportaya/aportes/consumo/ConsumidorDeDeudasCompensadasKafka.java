package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.DescontarLaCompensacion;
import bo.aportaya.aportes.aplicacion.DescontarLaCompensacion.Compensada;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link DescontarLaCompensacion}: escucha {@code garantia.deuda_compensada}. */
@Component
public class ConsumidorDeDeudasCompensadasKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final DescontarLaCompensacion compensacion;

    public ConsumidorDeDeudasCompensadasKafka(DescontarLaCompensacion compensacion) {
        this.compensacion = compensacion;
    }

    @KafkaListener(
            topics = "aportaya.garantia.deuda_compensada",
            groupId = "${spring.application.name}-deudas-compensadas")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        compensacion.descontar(leer(registro));
    }

    static Compensada leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new Compensada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(cuerpo.path("obligacionId").asText()),
                    Dinero.de(
                            cuerpo.path("monto").asText(),
                            Moneda.valueOf(cuerpo.path("moneda").asText())));
        } catch (JsonProcessingException | IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
