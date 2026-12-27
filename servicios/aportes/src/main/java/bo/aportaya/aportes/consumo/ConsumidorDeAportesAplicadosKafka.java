package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.AporteAplicado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link CU21ConfirmarAporte}: escucha {@code nucleo_financiero.aporte_aplicado}, el debito hecho.
 *
 * <p>No decide nada. Un mensaje al que le falta una cabecera o un campo se RECHAZA en vez de ignorarse: perderlo en silencio
 * deja un pago en proceso para siempre. <b>No se puede apagar</b>: sin esto ningun pago con saldo termina.
 */
@Component
public class ConsumidorDeAportesAplicadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAportesAplicadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Los debitos que avisa el nucleo, por resultado. Para los tableros: la alarma (ALR-61) sale de la base. */
    public static final String METRICA = "aportes.debitos";

    private final CU21ConfirmarAporte confirmar;
    private final MeterRegistry metricas;

    public ConsumidorDeAportesAplicadosKafka(CU21ConfirmarAporte confirmar, MeterRegistry metricas) {
        this.confirmar = confirmar;
        this.metricas = metricas;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.aporte_aplicado",
            groupId = "${spring.application.name}-confirmacion")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        AporteAplicado aviso = leer(registro);
        var resultado = confirmar.procesar(aviso);
        Counter.builder(METRICA)
                .tag("resultado", resultado.name())
                .register(metricas)
                .increment();
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info("aporte aplicado {} (pago {}) -> {}", aviso.eventoId(), aviso.pagoId(), resultado);
        if (resultado == CU21ConfirmarAporte.Resultado.CONTRADICCION
                || resultado == CU21ConfirmarAporte.Resultado.PAGO_INEXISTENTE) {
            BITACORA.error(
                    "pago {}: se debito y aca figura rechazado o no existe; lo resuelve una persona de operaciones",
                    aviso.pagoId());
        }
    }

    static AporteAplicado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new AporteAplicado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    uuid(cuerpo, "pagoId"),
                    uuid(cuerpo, "obligacionId"));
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
