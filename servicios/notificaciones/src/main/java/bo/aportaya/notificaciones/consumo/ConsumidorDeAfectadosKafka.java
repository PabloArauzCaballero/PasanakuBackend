package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link LecturaDeAfectados}. Sin interruptor, y en su propio grupo: miles de afectados no demoran los avisos
 * de un expediente. Usa {@link AvisosDelExpediente} porque deja la misma constancia por persona.
 */
@Component
public class ConsumidorDeAfectadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAfectadosKafka.class);

    private final AvisosDelExpediente avisos;

    public ConsumidorDeAfectadosKafka(AvisosDelExpediente avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(
            topics = "aportaya.seguridad.titular_afectado",
            groupId = "${spring.application.name}-afectados-por-incidentes")
    public void alAfectar(ConsumerRecord<String, String> registro) {
        var novedad = LecturaDeAfectados.leer(registro);
        var resultado = avisos.avisar(novedad, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca personas (regla 90.2.1).
        BITACORA.info("{} {} -> {}", registro.topic(), novedad.eventoId(), resultado);
    }
}
