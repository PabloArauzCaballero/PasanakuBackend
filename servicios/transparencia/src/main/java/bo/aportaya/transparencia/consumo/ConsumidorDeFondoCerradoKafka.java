package bo.aportaya.transparencia.consumo;

import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.cabecera;
import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.texto;

import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto.FondoCerrado;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * H3.S7.M3 · el borde con Kafka del logro «Grupo perfecto»: escucha {@code garantia.fondo_cerrado} (el cierre del ciclo
 * del grupo). Lee solo el {@code grupoId}: ni las cifras de la liquidacion (regla 90.2).
 *
 * <p>Si la puntualidad no se pudo saber, o hay atrasos en proceso de expediente, el mensaje se RECHAZA (excepcion) para
 * que se reintente: ignorarlo dejaria un grupo perfecto sin su logro. Un mensaje al que le falta algo tambien se
 * rechaza.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.logros.grupo-perfecto.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeFondoCerradoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeFondoCerradoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final OtorgarGrupoPerfecto otorgar;

    public ConsumidorDeFondoCerradoKafka(OtorgarGrupoPerfecto otorgar) {
        this.otorgar = otorgar;
    }

    @KafkaListener(
            topics = "aportaya.garantia.fondo_cerrado",
            groupId = "${spring.application.name}-grupo-perfecto-al-cerrar-el-fondo")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        FondoCerrado aviso = leer(registro);
        var resultado = otorgar.procesar(aviso);
        BITACORA.info("fondo cerrado {} (grupo {}) -> {}", aviso.eventoId(), aviso.grupoId(), resultado);
        if (resultado == OtorgarGrupoPerfecto.Resultado.SIN_DATOS_DE_PUNTUALIDAD
                || resultado == OtorgarGrupoPerfecto.Resultado.PENDIENTE_DE_EXPEDIENTES) {
            throw new IllegalStateException("Todavia no se puede decidir el logro del grupo: " + resultado);
        }
    }

    public static FondoCerrado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new FondoCerrado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "grupoId")));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }
}
