package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.AporteCerrado;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.ReembolsoAplicado;
import bo.aportaya.aportes.aplicacion.CU19SeguirElCierre.ReembolsoRechazado;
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
 * El borde con Kafka de {@link CU19SeguirElCierre}. Un mensaje ilegible se rechaza en vez de ignorarse: perderlo deja un
 * reembolso {@code EJECUTADO} de una plata que nunca salio.
 */
@Component
public class ConsumidorDelCierreDeAportesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDelCierreDeAportesKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CU19SeguirElCierre seguir;

    public ConsumidorDelCierreDeAportesKafka(CU19SeguirElCierre seguir) {
        this.seguir = seguir;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.aporte_cerrado",
            groupId = "${spring.application.name}-aportes-cerrados")
    public void alCerrarse(ConsumerRecord<String, String> registro) {
        AporteCerrado aviso = cerrado(registro);
        int rechazados = seguir.cerrado(aviso);
        BITACORA.info(
                "aporte cerrado del pago {}: {} reembolso(s) pedidos quedan rechazados", aviso.pagoId(), rechazados);
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.reembolso_rechazado",
            groupId = "${spring.application.name}-reembolsos-rechazados")
    public void alRechazarse(ConsumerRecord<String, String> registro) {
        ReembolsoRechazado aviso = rechazado(registro);
        if (seguir.rechazado(aviso)) {
            BITACORA.warn(
                    "reembolso {} rechazado por el libro ({}): no salio plata y la cuota recupera lo pagado",
                    aviso.reembolsoId(),
                    aviso.motivo());
        }
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.reembolso_aplicado",
            groupId = "${spring.application.name}-reembolsos-aplicados")
    public void alAplicarse(ConsumerRecord<String, String> registro) {
        ReembolsoAplicado aviso = aplicado(registro);
        if (seguir.aplicado(aviso)) {
            BITACORA.info("reembolso {} confirmado por el libro", aviso.reembolsoId());
        }
    }

    static ReembolsoAplicado aplicado(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        return new ReembolsoAplicado(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(cabecera(registro, "correlation_id")),
                uuid(cuerpo, "reembolsoId"),
                uuid(cuerpo, "pagoId"));
    }

    static AporteCerrado cerrado(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        UUID correlacion = UUID.fromString(cabecera(registro, "correlation_id"));
        return cuerpo.hasNonNull("motivo")
                ? new AporteCerrado(correlacion, uuid(cuerpo, "pagoId"), texto(cuerpo, "motivo"))
                : new AporteCerrado(correlacion, uuid(cuerpo, "pagoId"));
    }

    static ReembolsoRechazado rechazado(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        return new ReembolsoRechazado(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(cabecera(registro, "correlation_id")),
                uuid(cuerpo, "reembolsoId"),
                uuid(cuerpo, "pagoId"),
                texto(cuerpo, "motivo"));
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
