package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisosDelExpediente}. Sin interruptor: apagarlo dejaria correr plazos que la persona no conoce.
 */
@Component
public class ConsumidorDeExpedientesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeExpedientesKafka.class);

    private final AvisosDelExpediente avisos;

    public ConsumidorDeExpedientesKafka(AvisosDelExpediente avisos) {
        this.avisos = avisos;
    }

    // Escritos aca y no por constante: scripts/listar_topicos.py los lee para crear cada tema y su cola de fallos.
    @KafkaListener(
            topics = {
                "aportaya.nucleo_financiero.restitucion_por_avisar",
                "aportaya.garantia.incumplimiento_declarado",
                "aportaya.garantia.descargo_por_vencer",
                "aportaya.garantia.descargo_resuelto",
                "aportaya.garantia.expediente_firme",
                "aportaya.garantia.apelacion_resuelta"
            },
            groupId = "${spring.application.name}-expedientes")
    public void alCambiar(ConsumerRecord<String, String> registro) {
        var novedad = LecturaDeExpedientes.leer(registro);
        var resultado = avisos.avisar(novedad, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca montos ni personas (regla 90.2.1).
        BITACORA.info("{} {} -> {}", registro.topic(), novedad.eventoId(), resultado);
    }
}
