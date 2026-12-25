package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.ContarConversiones;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** CU-182 · el mismo hecho que confirma el aviso de dinero, leido aparte para medir (grupo de consumo propio). */
@Component
@ConditionalOnProperty(
        name = "aportaya.notificaciones.avisos-del-ciclo.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeConversionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeConversionesKafka.class);

    private final ContarConversiones conversiones;

    public ConsumidorDeConversionesKafka(ContarConversiones conversiones) {
        this.conversiones = conversiones;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.aporte_aplicado",
            groupId = "${spring.application.name}-conversiones")
    public void alAplicarAporte(ConsumerRecord<String, String> registro) {
        var aplicado = ConsumidorDeAvisosDelCicloKafka.leerAplicado(registro);
        int sumadas = conversiones.alAplicarAporte(aplicado, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("aporte aplicado {}: {} conversiones", aplicado.eventoId(), sumadas);
    }
}
