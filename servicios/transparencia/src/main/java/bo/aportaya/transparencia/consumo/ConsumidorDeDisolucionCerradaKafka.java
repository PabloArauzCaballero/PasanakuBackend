package bo.aportaya.transparencia.consumo;

import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.cabecera;
import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.texto;

import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.DisolucionCerrada;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * tanda2-l3l5 H1.S2.M14 · el borde con Kafka del sello por disolucion: escucha {@code garantia.disolucion_cerrada}
 * (pacto {@code contratos/pactos/garantia-transparencia-disolucion-cerrada.json}). Lee solo identificadores e instante
 * ({@code disolucionId}, {@code grupoId}, {@code momento}): ni las cifras de la liquidacion.
 *
 * <p>Un mensaje al que le falta algo se RECHAZA (excepcion): ignorarlo dejaria una disolucion cerrada sin sello. Un
 * evento anterior a la ampliacion del pacto (sin {@code grupoId}) tambien se rechaza y no se marca consumido: quien
 * despliegue primero {@code entregas} no deja eventos viejos en la cola (expandir antes de consumir, regla 98.1.3).
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.sello-por-periodo.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeDisolucionCerradaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeDisolucionCerradaKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CU72SellarAlRecaudarseElPeriodo sellar;

    public ConsumidorDeDisolucionCerradaKafka(CU72SellarAlRecaudarseElPeriodo sellar) {
        this.sellar = sellar;
    }

    @KafkaListener(
            topics = "aportaya.garantia.disolucion_cerrada",
            groupId = "${spring.application.name}-sello-por-disolucion")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        DisolucionCerrada aviso = leer(registro);
        var salida = sellar.procesarDisolucion(aviso);
        BITACORA.info(
                "disolucion cerrada {} (grupo {}, disolucion {}) -> {}",
                aviso.eventoId(),
                aviso.grupoId(),
                aviso.disolucionId(),
                salida.resultado());
    }

    public static DisolucionCerrada leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new DisolucionCerrada(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "disolucionId")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    OffsetDateTime.parse(texto(cuerpo, "momento")));
        } catch (JsonProcessingException | IllegalArgumentException | DateTimeParseException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }
}
