package bo.aportaya.entregas.consumo;

import bo.aportaya.entregas.aplicacion.AvisarEntregaEnEspera;
import bo.aportaya.entregas.aplicacion.AvisarEntregaEnEspera.PeriodoSinCompletar;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisarEntregaEnEspera}: escucha {@code aportes.periodo_sin_completar}
 * ({@code contratos/pactos/aportes-entregas-periodo-sin-completar.json}).
 *
 * <p>Se enciende junto con la entrega automatica porque necesita la copia de los turnos, que solo se recibe con ella
 * encendida ({@link ConsumidorDeTurnosAsignadosKafka}).
 */
@Component
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class ConsumidorDePeriodoSinCompletarKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDePeriodoSinCompletarKafka.class);

    private final AvisarEntregaEnEspera avisar;

    public ConsumidorDePeriodoSinCompletarKafka(AvisarEntregaEnEspera avisar) {
        this.avisar = avisar;
    }

    @KafkaListener(
            topics = "aportaya.aportes.periodo_sin_completar",
            groupId = "${spring.application.name}-periodo-sin-completar")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var evento = leer(registro);
        var resultado = avisar.procesar(evento);
        BITACORA.info("periodo {} sin completar (evento {}) -> {}", evento.periodoId(), evento.eventoId(), resultado);
    }

    static PeriodoSinCompletar leer(ConsumerRecord<String, String> registro) {
        var cuerpo = LecturaDelSobre.cuerpo(registro);
        return new PeriodoSinCompletar(
                LecturaDelSobre.cabecera(registro, "event_id"),
                LecturaDelSobre.cabecera(registro, "correlation_id"),
                LecturaDelSobre.uuid(cuerpo, "periodoId"),
                LecturaDelSobre.uuid(cuerpo, "grupoId"));
    }
}
