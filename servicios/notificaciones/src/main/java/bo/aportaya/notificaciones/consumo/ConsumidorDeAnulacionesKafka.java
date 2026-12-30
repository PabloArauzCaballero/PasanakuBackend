package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeExpedienteAnulado;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisoDeExpedienteAnulado}. */
@Component
public class ConsumidorDeAnulacionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAnulacionesKafka.class);

    private final AvisoDeExpedienteAnulado aviso;

    public ConsumidorDeAnulacionesKafka(AvisoDeExpedienteAnulado aviso) {
        this.aviso = aviso;
    }

    // Escrito aca y no por constante: scripts/listar_topicos.py lo lee para crear el tema y su cola de fallos.
    @KafkaListener(topics = "aportaya.garantia.atraso_desestimado", groupId = "${spring.application.name}-anulaciones")
    public void alDesestimar(ConsumerRecord<String, String> registro) {
        LecturaDeAnulaciones.leer(registro).ifPresent(anulacion -> {
            var resultado = aviso.avisar(anulacion, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
            // Identificadores y resultado; nunca personas ni montos (regla 90.2.1).
            BITACORA.info("{} {} -> {}", registro.topic(), anulacion.eventoId(), resultado);
        });
    }
}
