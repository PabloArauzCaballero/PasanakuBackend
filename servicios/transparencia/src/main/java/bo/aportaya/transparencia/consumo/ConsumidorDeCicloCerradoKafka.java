package bo.aportaya.transparencia.consumo;

import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.cabecera;
import static bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka.texto;

import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfectoAlCerrarseElCiclo.CicloCerrado;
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
 * H3.S7.M3 · el borde con Kafka de «Grupo perfecto»: escucha {@code grupos.ciclo_cerrado} (pacto
 * {@code contratos/pactos/grupos-transparencia-ciclo-cerrado.json}). Lee solo identificadores y el numero de ciclo.
 *
 * <p>Un mensaje al que le falta algo, con un uuid ilegible o con un ciclo que no es un entero positivo se RECHAZA
 * (excepcion): ignorarlo dejaria un ciclo cerrado sin evaluar. Los datos de personas no viajan en el evento.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.logros.grupo-perfecto.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeCicloCerradoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCicloCerradoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final OtorgarGrupoPerfectoAlCerrarseElCiclo otorgar;

    public ConsumidorDeCicloCerradoKafka(OtorgarGrupoPerfectoAlCerrarseElCiclo otorgar) {
        this.otorgar = otorgar;
    }

    @KafkaListener(topics = "aportaya.grupos.ciclo_cerrado", groupId = "${spring.application.name}-grupo-perfecto")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        CicloCerrado aviso = leer(registro);
        var salida = otorgar.procesar(aviso);
        BITACORA.info(
                "ciclo cerrado {} (grupo {}, ciclo {}) -> {}",
                aviso.eventoId(),
                aviso.grupoId(),
                aviso.ciclo(),
                salida);
    }

    public static CicloCerrado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            int ciclo = Integer.parseInt(texto(cuerpo, "ciclo"));
            if (ciclo < 1) {
                throw new IllegalArgumentException("El ciclo debe ser un entero positivo");
            }
            return new CicloCerrado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(texto(cuerpo, "grupoId")),
                    ciclo);
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }
}
