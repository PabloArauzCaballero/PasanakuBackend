package bo.aportaya.grupos.consumo;

import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado;
import bo.aportaya.grupos.aplicacion.DevolverTurnoCobrado.TurnoDevuelto;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link DevolverTurnoCobrado} (pacto {@code contratos/pactos/entregas-grupos-turno-devuelto.json}). En su
 * propia clase y con su propio grupo: compartiendo hilo con {@code turno_entregado}, un mensaje que se reintenta en uno frenaria la
 * lectura del otro, que puede ser justo el que espera. Va con la misma bandera: marcar sin poder deshacer no sirve.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.grupos.turnos-entregados.consumo-habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeTurnosDevueltosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeTurnosDevueltosKafka.class);

    private final DevolverTurnoCobrado devolver;

    public ConsumidorDeTurnosDevueltosKafka(DevolverTurnoCobrado devolver) {
        this.devolver = devolver;
    }

    @KafkaListener(topics = "aportaya.entregas.turno_devuelto", groupId = "${spring.application.name}-turnos-devueltos")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        TurnoDevuelto aviso = leer(registro);
        var resultado = devolver.procesar(aviso);
        BITACORA.info(
                "turno devuelto {} (grupo {}, orden {}) -> {}",
                aviso.turnoId(),
                aviso.grupoId(),
                aviso.ordenId(),
                resultado);
    }

    static TurnoDevuelto leer(ConsumerRecord<String, String> registro) {
        return AvisoDeTurno.leer(
                registro,
                a -> new TurnoDevuelto(
                        a.eventoId(),
                        a.correlationId(),
                        a.uuid("grupoId"),
                        a.uuid("periodoId"),
                        a.uuid("turnoId"),
                        a.uuid("ordenId"),
                        a.uuid("entregaId"),
                        a.momento("devueltoEn")));
    }
}
