package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.ReembolsoAplicado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link IngresoAlFondo#reembolsar}: escucha {@code nucleo_financiero.reembolso_aplicado}. Los que no
 * salieron del fondo de garantia pasan sin escribir nada. Un mensaje mal formado o con un importe imposible se RECHAZA.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.garantia.consumo-de-aportes-aplicados.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeReembolsosAplicadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReembolsosAplicadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final IngresoAlFondo ingreso;

    public ConsumidorDeReembolsosAplicadosKafka(IngresoAlFondo ingreso) {
        this.ingreso = ingreso;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.reembolso_aplicado",
            groupId = "${spring.application.name}-reembolsos-aplicados")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        ReembolsoAplicado reembolso = leer(registro);
        var resultado = ingreso.reembolsar(reembolso);
        if (resultado != IngresoAlFondo.Resultado.NO_ES_DEL_FONDO) {
            // Lo que quedo sin descontar necesita a una persona: que no se confunda con un caso normal.
            BITACORA.atLevel(resultado == IngresoAlFondo.Resultado.PENDIENTE_DE_TESORERIA ? Level.WARN : Level.INFO)
                    .log(
                            "reembolso {} (cobro {}) -> {}",
                            reembolso.eventoId(),
                            reembolso.transaccionOriginalId(),
                            resultado);
        }
    }

    static ReembolsoAplicado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            Dinero original = importe(cuerpo, "montoOriginal");
            Dinero devuelto = importe(cuerpo, "monto");
            if (devuelto.esMayorQue(original)) {
                throw new IllegalArgumentException("Se devuelve mas que lo cobrado");
            }
            return new ReembolsoAplicado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    uuid(cuerpo, "transaccionOriginalId"),
                    uuid(cuerpo, "transaccionDevolucionId"),
                    uuid(cuerpo, "grupoId"),
                    original,
                    devuelto,
                    texto(cuerpo, "destino"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static Dinero importe(JsonNode cuerpo, String campo) {
        BigDecimal valor = new BigDecimal(texto(cuerpo, campo));
        if (valor.signum() <= 0 || valor.scale() > 2) {
            throw new IllegalArgumentException(campo + " no es un importe positivo con dos decimales");
        }
        return Dinero.de(valor.setScale(2).toPlainString(), Moneda.valueOf(texto(cuerpo, "moneda")));
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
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
