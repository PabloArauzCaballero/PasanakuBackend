package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.DevolverElFondoDelGrupoPerfecto;
import bo.aportaya.garantia.aplicacion.DevolverElFondoDelGrupoPerfecto.GrupoPerfectoOtorgado;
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
 * H3.S7.M3 · el borde con Kafka de la devolucion anticipada del fondo (CU-29): escucha
 * {@code transparencia.grupo_perfecto_otorgado} (pacto
 * {@code contratos/pactos/transparencia-garantia-grupo-perfecto-otorgado.json}). Un mensaje mal formado se RECHAZA, no se
 * ignora: perderlo deja a un grupo perfecto con su fondo retenido.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.garantia.consumo-de-grupo-perfecto.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeGrupoPerfectoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeGrupoPerfectoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final DevolverElFondoDelGrupoPerfecto devolucion;

    public ConsumidorDeGrupoPerfectoKafka(DevolverElFondoDelGrupoPerfecto devolucion) {
        this.devolucion = devolucion;
    }

    @KafkaListener(
            topics = "aportaya.transparencia.grupo_perfecto_otorgado",
            groupId = "${spring.application.name}-grupo-perfecto")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        GrupoPerfectoOtorgado aviso = leer(registro);
        var resultado = devolucion.ejecutar(aviso);
        BITACORA.info(
                "grupo perfecto {} (grupo {}, ciclo {}) -> {}",
                aviso.eventoId(),
                aviso.grupoId(),
                aviso.ciclo(),
                resultado);
    }

    public static GrupoPerfectoOtorgado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            int ciclo = Integer.parseInt(texto(cuerpo, "ciclo"));
            if (ciclo < 1) {
                throw new IllegalArgumentException("El ciclo debe ser un entero positivo");
            }
            return new GrupoPerfectoOtorgado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    ciclo);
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
