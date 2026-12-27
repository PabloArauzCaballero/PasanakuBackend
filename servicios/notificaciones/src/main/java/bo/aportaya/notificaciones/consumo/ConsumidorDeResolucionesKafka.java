package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link LecturaDeResoluciones}. Sin interruptor: son avisos que la persona necesita para defenderse. */
@Component
public class ConsumidorDeResolucionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeResolucionesKafka.class);

    private final AvisosDeMovimientos avisos;

    public ConsumidorDeResolucionesKafka(AvisosDeMovimientos avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(
            topics = {
                "aportaya.cumplimiento.reclamo_respondido",
                "aportaya.cumplimiento.reclamo_prorrogado",
                "aportaya.cumplimiento.instancia_resuelta",
                "aportaya.cumplimiento.diligencia_observada",
                "aportaya.garantia.usuario_restringido",
                "aportaya.garantia.restriccion_levantada",
                "aportaya.organizador.sancionado",
                "aportaya.organizador.apelacion_resuelta",
                "aportaya.identidad.medida_cuenta_propuesta",
                "aportaya.identidad.medida_cuenta_decidida",
                "aportaya.identidad.medida_cuenta_revocada",
                "aportaya.identidad.medida_cuenta_firme",
                "aportaya.identidad.medida_cuenta_entrega_liberada"
            },
            groupId = "${spring.application.name}-avisos-de-resoluciones")
    public void alResolverse(ConsumerRecord<String, String> registro) {
        var movimiento = LecturaDeResoluciones.leer(registro);
        var resultado = avisos.avisar(movimiento, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca personas (regla 90.2.1).
        BITACORA.info("{} {} -> {}", registro.topic(), movimiento.eventoId(), resultado);
    }
}
