package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos;
import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link LecturaDeReclamos}, con su propio grupo: si {@code cumplimiento} no contesta, los demas avisos
 * no esperan detras. Existe solo con las consultas encendidas: sin credencial no se podria saber a quien avisar, y el grupo
 * lee desde el principio cuando se enciende.
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.consultas.habilitado", havingValue = "true")
public class ConsumidorDeReclamosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReclamosKafka.class);

    private final AvisosDeMovimientos avisos;
    private final DeQuienEsElReclamo dueno;

    public ConsumidorDeReclamosKafka(AvisosDeMovimientos avisos, DeQuienEsElReclamo dueno) {
        this.avisos = avisos;
        this.dueno = dueno;
    }

    @KafkaListener(
            topics = {
                "aportaya.cumplimiento.reclamo_respondido",
                "aportaya.cumplimiento.reclamo_prorrogado",
                "aportaya.cumplimiento.instancia_resuelta"
            },
            groupId = "${spring.application.name}-avisos-de-reclamos")
    public void alResolverse(ConsumerRecord<String, String> registro) {
        var movimiento = LecturaDeReclamos.leer(registro, dueno);
        var resultado = avisos.avisar(movimiento, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca personas (regla 90.2.1).
        BITACORA.info("{} {} -> {}", registro.topic(), movimiento.eventoId(), resultado);
    }
}
