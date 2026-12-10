package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdoDelGrupo;
import bo.aportaya.garantia.aplicacion.DisolucionPorAcuerdoDelGrupo.AcuerdoResuelto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * H3.S4.M5 · el borde con Kafka de {@link DisolucionPorAcuerdoDelGrupo}: escucha {@code grupos.acuerdo_resuelto}. Un
 * mensaje mal formado se RECHAZA sin tocar la base. Nace APAGADO ({@code aportaya.garantia.disolucion-por-acuerdo.habilitado})
 * hasta que los duenos de las cifras (aportes, entregas, nucleo-financiero) publiquen el adaptador real de
 * {@code CifrasDeLosDuenos}: encendido sin el, cada mensaje fallaria cerrado y se reintentaria sin fin.
 */
@Component
@ConditionalOnProperty(name = "aportaya.garantia.disolucion-por-acuerdo.habilitado", havingValue = "true")
public class ConsumidorDeAcuerdoResueltoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAcuerdoResueltoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DisolucionPorAcuerdoDelGrupo disolucion;

    public ConsumidorDeAcuerdoResueltoKafka(DisolucionPorAcuerdoDelGrupo disolucion) {
        this.disolucion = disolucion;
    }

    @KafkaListener(
            topics = "aportaya.grupos.acuerdo_resuelto",
            groupId = "${spring.application.name}-disolucion-por-acuerdo",
            properties = "auto.offset.reset=earliest")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AcuerdoResuelto acuerdo = leer(registro);
        var resultado = disolucion.procesar(acuerdo);
        // Identificadores y resultado; nunca importes ni datos de personas (regla 90.2.1).
        BITACORA.info("acuerdo resuelto {} (grupo {}) -> {}", acuerdo.eventoId(), acuerdo.grupoId(), resultado);
    }

    public static AcuerdoResuelto leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new AcuerdoResuelto(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    texto(cuerpo, "tipo"),
                    texto(cuerpo, "estado"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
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
