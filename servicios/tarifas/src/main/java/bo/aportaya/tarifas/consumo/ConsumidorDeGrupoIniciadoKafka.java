package bo.aportaya.tarifas.consumo;

import bo.aportaya.tarifas.aplicacion.CongelarParametrosDelGrupo;
import bo.aportaya.tarifas.aplicacion.CongelarParametrosDelGrupo.GrupoIniciado;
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
 * El borde con Kafka de {@link CongelarParametrosDelGrupo}: escucha {@code grupos.grupo_iniciado} (R-TAR-17).
 *
 * <p>No decide nada: lee las cabeceras {@code event_id} y {@code correlation_id} y el {@code grupoId} del cuerpo; el
 * resto del evento es de otros consumidores y se ignora. Un mensaje al que le falta algo, o con un identificador que no
 * es UUID, se RECHAZA (excepcion): perderlo en silencio deja al grupo sin sus parametros congelados.
 *
 * <p>Encendido por omision ({@code aportaya.parametros.congelamiento-habilitado}); apagarlo es una decision de
 * operaciones. Un rechazo NO marca el evento como consumido.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.parametros.congelamiento-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeGrupoIniciadoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeGrupoIniciadoKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CongelarParametrosDelGrupo congelar;

    public ConsumidorDeGrupoIniciadoKafka(CongelarParametrosDelGrupo congelar) {
        this.congelar = congelar;
    }

    @KafkaListener(
            topics = "aportaya.grupos.grupo_iniciado",
            groupId = "${spring.application.name}-parametros-congelados")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        GrupoIniciado grupo = leer(registro);
        var resultado = congelar.procesar(grupo);
        // Identificadores y resultados, nunca datos de personas (regla 90.2).
        BITACORA.info("grupo iniciado {} (grupo {}) -> {}", grupo.eventoId(), grupo.grupoId(), resultado);
    }

    static GrupoIniciado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject() || !cuerpo.hasNonNull("grupoId")) {
                throw new IllegalArgumentException("El evento no trae grupoId");
            }
            return new GrupoIniciado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(cuerpo.get("grupoId").asText()));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
