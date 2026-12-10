package bo.aportaya.garantia.consumo;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * R19-02 · el borde con Kafka de {@link ExpedientePorCuotaEnMora}: escucha {@code aportes.cuota_en_mora} (pacto
 * {@code contratos/pactos/aportes-garantia-cuota-en-mora.json}). Un mensaje mal formado, con saldo no positivo o con menos
 * de un dia de mora se RECHAZA sin tocar la base: no se abre un expediente sobre un hecho que no se pudo leer.
 */
@Component
@ConditionalOnProperty(name = "aportaya.garantia.expediente-automatico.habilitado", havingValue = "true")
public class ConsumidorDeCuotasEnMoraKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCuotasEnMoraKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final ExpedientePorCuotaEnMora expedientes;

    public ConsumidorDeCuotasEnMoraKafka(ExpedientePorCuotaEnMora expedientes) {
        this.expedientes = expedientes;
    }

    // R19-02r · el grupo nace apagado (aportaya.garantia.expediente-automatico.habilitado=false): sin `earliest`, al
    // encenderlo arrancaria en `latest` (omision de Kafka) y las cuotas que pasaron a mora mientras tanto quedarian sin
    // expediente. Releer lo retenido es seguro: el consumidor es idempotente por event_id y por obligacion.
    @KafkaListener(
            topics = "aportaya.aportes.cuota_en_mora",
            groupId = "${spring.application.name}-cuotas-en-mora",
            properties = "auto.offset.reset=earliest")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        CuotaEnMora cuota = leer(registro);
        var resultado = expedientes.procesar(cuota);
        // Identificadores y resultado; nunca importes ni datos de personas (regla 90.2.1).
        BITACORA.info("cuota en mora {} (obligacion {}) -> {}", cuota.eventoId(), cuota.obligacionId(), resultado);
    }

    static CuotaEnMora leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            BigDecimal monto = new BigDecimal(texto(cuerpo, "montoPendiente"));
            if (monto.signum() <= 0 || monto.scale() > 2) {
                throw new IllegalArgumentException("montoPendiente no es un importe positivo con dos decimales");
            }
            if (!cuerpo.path("diasMora").canConvertToInt()
                    || cuerpo.path("diasMora").asInt() < 1) {
                throw new IllegalArgumentException("diasMora no es un entero >= 1");
            }
            return new CuotaEnMora(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    uuid(cuerpo, "obligacionId"),
                    uuid(cuerpo, "grupoId"),
                    uuid(cuerpo, "periodoId"),
                    uuid(cuerpo, "cupoId"),
                    uuid(cuerpo, "participanteId"),
                    Dinero.de(monto.setScale(2).toPlainString(), Moneda.valueOf(texto(cuerpo, "moneda"))),
                    cuerpo.path("diasMora").asInt(),
                    finDeGracia(cuerpo));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    /** Opcional (aportes 2.4.0): ISO yyyy-MM-dd; si viene mal formado se RECHAZA, no se adivina. */
    private static java.time.LocalDate finDeGracia(JsonNode cuerpo) {
        if (!cuerpo.hasNonNull("finDeGracia")) {
            return null;
        }
        try {
            return java.time.LocalDate.parse(cuerpo.get("finDeGracia").asText());
        } catch (java.time.format.DateTimeParseException malo) {
            throw new IllegalArgumentException("finDeGracia no es una fecha ISO yyyy-MM-dd");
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
