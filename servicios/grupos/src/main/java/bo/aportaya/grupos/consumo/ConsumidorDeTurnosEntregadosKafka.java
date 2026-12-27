package bo.aportaya.grupos.consumo;

import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.TurnoEntregado;
import org.apache.kafka.clients.consumer.ConsumerRecord;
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
        return AvisoDeTurno.leer(
                registro,
                a -> new TurnoEntregado(
                        a.eventoId(),
                        a.correlationId(),
                        a.uuid("grupoId"),
                        a.uuid("periodoId"),
                        a.uuid("turnoId"),
                        a.uuid("participanteId"),
                        a.uuid("entregaId"),
                        a.momento("entregadoEn")));
    }
}
