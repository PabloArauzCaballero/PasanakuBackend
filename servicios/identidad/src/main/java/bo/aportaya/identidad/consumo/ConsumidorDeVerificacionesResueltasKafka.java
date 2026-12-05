package bo.aportaya.identidad.consumo;

import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.VerificacionResuelta;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link ActivacionPorVerificacionKyc}: escucha {@code kyc.verificacion_resuelta}
 * ({@code contratos/pactos/kyc-identidad-verificacion-resuelta.json}) y activa la cuenta aprobada. No decide nada.
 * Encendido por omision ({@code aportaya.identidad.activacion-por-kyc.habilitado}). Un sobre fuera del pacto (falta una
 * cabecera o un campo, o la decision o el nivel no estan en sus enumerados) se RECHAZA con excepcion y NO se marca como
 * consumido; el manejo de errores es el del contenedor de Spring Kafka.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.identidad.activacion-por-kyc.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeVerificacionesResueltasKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeVerificacionesResueltasKafka.class);

    private final ActivacionPorVerificacionKyc activacion;

    public ConsumidorDeVerificacionesResueltasKafka(ActivacionPorVerificacionKyc activacion) {
        this.activacion = activacion;
    }

    @KafkaListener(
            topics = "aportaya.kyc.verificacion_resuelta",
            groupId = "${spring.application.name}-verificaciones-resueltas")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        VerificacionResuelta evento = leer(registro);
        var resultado = activacion.aplicar(evento);
        // Identificadores y resultados, nunca datos de personas (regla 90.2).
        BITACORA.info(
                "verificacion resuelta {} (evento {}) -> {}", evento.verificacionId(), evento.eventoId(), resultado);
    }

    static VerificacionResuelta leer(ConsumerRecord<String, String> registro) {
        var sobre = SobreDeEvento.de(registro);
        return new VerificacionResuelta(
                sobre.eventoId(),
                sobre.correlationId(),
                sobre.uuid("verificacionId"),
                sobre.uuid("usuarioId"),
                sobre.texto("decision"),
                sobre.texto("nivelKyc"),
                sobre.uuid("revisadaPor"));
    }
}
