package bo.aportaya.aportes.consumo;

import bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado;
import bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado.ParticipanteRetirado;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
 * El borde con Kafka de {@link AnularCuotasDelRetirado}: escucha {@code grupos.participante_retirado} (pacto
 * {@code contratos/pactos/grupos-aportes-participante-retirado.json}). La persona es la clave del mensaje (el agregado) y el
 * dia del retiro sale de {@code occurred_at}: el cuerpo no hace falta. Lo que venga incompleto se RECHAZA; ignorarlo dejaria a
 * alguien que se fue acumulando mora.
 *
 * <p>Encendido por omision ({@code aportaya.participante-retirado.consumo-habilitado}).
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.participante-retirado.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeParticipantesRetiradosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeParticipantesRetiradosKafka.class);

    private final AnularCuotasDelRetirado anular;

    public ConsumidorDeParticipantesRetiradosKafka(AnularCuotasDelRetirado anular) {
        this.anular = anular;
    }

    @KafkaListener(
            topics = "aportaya.grupos.participante_retirado",
            groupId = "${spring.application.name}-participante-retirado")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        ParticipanteRetirado retirado = leer(registro);
        var salida = anular.procesar(retirado);
        // Identificadores y conteos, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "participante retirado {} -> {} ({} cuota(s) anuladas)",
                retirado.participanteId(),
                salida.nuevo() ? "APLICADO" : "DUPLICADO",
                salida.anuladas());
    }

    static ParticipanteRetirado leer(ConsumerRecord<String, String> registro) {
        try {
            if (registro.key() == null) {
                throw new IllegalArgumentException("Falta la clave con el participante");
            }
            return new ParticipanteRetirado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    UUID.fromString(registro.key()),
                    Instant.parse(cabecera(registro, "occurred_at")));
        } catch (IllegalArgumentException | DateTimeParseException ilegible) {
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
