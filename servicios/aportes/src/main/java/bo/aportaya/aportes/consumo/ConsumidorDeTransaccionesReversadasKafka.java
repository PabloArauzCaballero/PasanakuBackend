package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte;
import bo.aportaya.aportes.aplicacion.CU14RevertirAporte.TransaccionReversada;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link CU14RevertirAporte} (P-22): escucha {@code nucleo_financiero.transaccion_reversada}.
 *
 * <p>No decide nada: lee el sobre (cabeceras {@code event_id} y {@code correlation_id}; cuerpo con la original, el origen,
 * el importe y la moneda, pacto {@code contratos/pactos/nucleo-financiero-aportes-transaccion-reversada.json}) y se lo
 * entrega. Un reverso que no es de un aporte se lee igual y pasa sin efecto. Un mensaje al que le falta una cabecera o un
 * campo, con un identificador que no es UUID, un importe que no es decimal o una moneda desconocida se RECHAZA (excepcion)
 * en vez de ignorarse: perderlo en silencio deja la cuota {@code PAGADO} con la plata ya devuelta.
 *
 * <p><b>Encendido por omision</b> ({@code aportaya.reversas.consumo-habilitado}), como la compensacion.
 */
@Component
@ConditionalOnProperty(name = "aportaya.reversas.consumo-habilitado", havingValue = "true", matchIfMissing = true)
public class ConsumidorDeTransaccionesReversadasKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeTransaccionesReversadasKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** R8-24 · cuantas reversas se aplican y cuantas no, por resultado: lo que no se aplica tambien se puede alertar. */
    public static final String METRICA = "aportes.reversas";

    private final CU14RevertirAporte revertir;
    private final MeterRegistry metricas;

    public ConsumidorDeTransaccionesReversadasKafka(CU14RevertirAporte revertir, MeterRegistry metricas) {
        this.revertir = revertir;
        this.metricas = metricas;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.transaccion_reversada",
            groupId = "${spring.application.name}-reversas")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        TransaccionReversada reverso = leer(registro);
        var salida = revertir.procesar(reverso);
        Counter.builder(METRICA)
                .tag("resultado", salida.resultado().name())
                .register(metricas)
                .increment();
        if (salida.resultado() == CU14RevertirAporte.Resultado.NO_ES_UN_APORTE) {
            return;
        }
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "reverso {} (original {}) -> {}",
                reverso.eventoId(),
                reverso.transaccionOriginalId(),
                salida.resultado());
        if (salida.resultado() == CU14RevertirAporte.Resultado.NO_REVERTIBLE
                || salida.resultado() == CU14RevertirAporte.Resultado.REVERSO_DE_UN_REVERSO
                || salida.resultado() == CU14RevertirAporte.Resultado.SIN_PAGO_QUE_COINCIDA
                || salida.resultado() == CU14RevertirAporte.Resultado.OBLIGACION_INEXISTENTE) {
            BITACORA.warn(
                    "reverso de la original {}: la cuota no se revierte sola ({}); registrado en comun.bitacora_evento"
                            + " (entidad transaccion_reversada) para operaciones",
                    reverso.transaccionOriginalId(),
                    salida.resultado());
        }
    }

    static TransaccionReversada leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new TransaccionReversada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    uuid(cuerpo, "transaccionOriginalId"),
                    texto(cuerpo, "origenTipo"),
                    uuid(cuerpo, "origenId"),
                    Dinero.de(texto(cuerpo, "monto"), Moneda.valueOf(texto(cuerpo, "moneda"))),
                    cuerpo.hasNonNull("pagoId") ? Optional.of(uuid(cuerpo, "pagoId")) : Optional.empty());
        } catch (JsonProcessingException | IllegalArgumentException | ErrorDeDominio ilegible) {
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
