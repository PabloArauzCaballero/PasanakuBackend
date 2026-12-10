package bo.aportaya.transparencia.consumo;

import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.PeriodoRecaudado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link CU72SellarAlRecaudarseElPeriodo}: escucha {@code aportes.periodo_recaudado} (pacto
 * {@code contratos/pactos/aportes-transparencia-periodo-recaudado.json}, el mismo evento que consume entregas).
 *
 * <p>No decide nada: lee el sobre (cabeceras {@code event_id} y {@code correlation_id}, cuerpo con {@code periodoId},
 * {@code grupoId}, {@code motivo} y {@code ocurridoEn}) y se lo entrega. Un mensaje al que le falta algo se RECHAZA
 * (excepcion): ignorarlo en silencio dejaria un periodo recaudado sin sello. Un rechazo NO marca el evento como consumido.
 * Encendido por omision ({@code aportaya.sello-por-periodo.consumo-habilitado}).
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.sello-por-periodo.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDePeriodoRecaudadoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDePeriodoRecaudadoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CU72SellarAlRecaudarseElPeriodo sellar;

    public ConsumidorDePeriodoRecaudadoKafka(CU72SellarAlRecaudarseElPeriodo sellar) {
        this.sellar = sellar;
    }

    @KafkaListener(
            topics = "aportaya.aportes.periodo_recaudado",
            groupId = "${spring.application.name}-sello-por-periodo")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        PeriodoRecaudado aviso = leer(registro);
        var salida = sellar.procesar(aviso);
        // Identificadores y resultado, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "periodo recaudado {} (grupo {}, periodo {}) -> {}",
                aviso.eventoId(),
                aviso.grupoId(),
                aviso.periodoId(),
                salida.resultado());
    }

    public static PeriodoRecaudado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new PeriodoRecaudado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "periodoId")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    texto(cuerpo, "motivo"),
                    OffsetDateTime.parse(texto(cuerpo, "ocurridoEn")));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeParseException ilegible) {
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
