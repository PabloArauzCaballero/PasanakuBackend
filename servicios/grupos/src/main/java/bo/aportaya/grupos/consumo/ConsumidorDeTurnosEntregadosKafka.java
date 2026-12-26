package bo.aportaya.grupos.consumo;

import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.TurnoEntregado;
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
 * El borde con Kafka de {@link MarcarTurnoCobrado}: escucha {@code entregas.turno_entregado} (pacto
 * {@code contratos/pactos/entregas-grupos-turno-entregado.json}). No decide nada. Un mensaje mal formado se RECHAZA: perderlo en
 * silencio deja a alguien que ya cobro figurando como si no.
 *
 * <p>Encendido por omision ({@code aportaya.grupos.turnos-entregados.consumo-habilitado}): sin el, ningun grupo termina.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.grupos.turnos-entregados.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeTurnosEntregadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeTurnosEntregadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final MarcarTurnoCobrado marcar;

    public ConsumidorDeTurnosEntregadosKafka(MarcarTurnoCobrado marcar) {
        this.marcar = marcar;
    }

    @KafkaListener(
            topics = "aportaya.entregas.turno_entregado",
            groupId = "${spring.application.name}-turnos-entregados")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        TurnoEntregado aviso = leer(registro);
        var resultado = marcar.procesar(aviso);
        // Identificadores y resultados, nunca datos de personas (regla 90.2).
        BITACORA.info("turno entregado {} (grupo {}) -> {}", aviso.turnoId(), aviso.grupoId(), resultado);
    }

    static TurnoEntregado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return new TurnoEntregado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    uuid(cuerpo, "grupoId"),
                    uuid(cuerpo, "periodoId"),
                    uuid(cuerpo, "turnoId"),
                    uuid(cuerpo, "participanteId"),
                    uuid(cuerpo, "entregaId"));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo)) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return UUID.fromString(cuerpo.get(campo).asText());
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
