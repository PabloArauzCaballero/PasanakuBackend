package bo.aportaya.identidad.consumo;

import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.RevisionPorVerificacionKyc.VerificacionIniciada;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link RevisionPorVerificacionKyc}: escucha {@code kyc.verificacion_iniciada}
 * ({@code contratos/pactos/kyc-identidad-verificacion-iniciada.json}) y pasa a revision la cuenta que se abrio sin
 * documento. No decide nada. Mismo interruptor que {@link ConsumidorDeVerificacionesResueltasKafka}
 * ({@code aportaya.identidad.activacion-por-kyc.habilitado}). Un sobre fuera del pacto se RECHAZA con excepcion y NO se
 * marca como consumido.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.identidad.activacion-por-kyc.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeVerificacionesIniciadasKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeVerificacionesIniciadasKafka.class);

    private final RevisionPorVerificacionKyc revision;

    public ConsumidorDeVerificacionesIniciadasKafka(RevisionPorVerificacionKyc revision) {
        this.revision = revision;
    }

    @KafkaListener(
            topics = "aportaya.kyc.verificacion_iniciada",
            groupId = "${spring.application.name}-verificaciones-iniciadas")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        VerificacionIniciada evento = leer(registro);
        var resultado = revision.aplicar(evento);
        // Identificadores y resultados, nunca datos de personas (regla 90.2).
        BITACORA.info(
                "verificacion iniciada {} (evento {}) -> {}", evento.verificacionId(), evento.eventoId(), resultado);
    }

    static VerificacionIniciada leer(ConsumerRecord<String, String> registro) {
        var sobre = SobreDeEvento.de(registro);
        return new VerificacionIniciada(
                sobre.eventoId(),
                sobre.correlationId(),
                sobre.uuid("verificacionId"),
                sobre.uuid("usuarioId"),
                sobre.texto("nivelSolicitado"));
    }
}
