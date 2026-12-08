package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link ConsumoDeReembolsos}: lee el sobre de {@code aportes.reembolso_ejecutado} y se lo entrega.
 * No decide nada. Un mensaje al que le falta una cabecera o un campo, con un id que no es UUID, un importe mal formado o
 * una moneda desconocida se RECHAZA (excepcion): perder en silencio un reembolso deja al participante sin su dinero.
 *
 * <p>Encendido por omision, junto con el consumo de aportes (es el camino normal del dinero, su espejo): un rechazo NO
 * marca el evento como consumido y reprocesar el tema repite solo lo que falto.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.contabilidad.consumo-de-aportes.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeReembolsosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReembolsosKafka.class);

    private final ConsumoDeReembolsos consumo;

    public ConsumidorDeReembolsosKafka(ConsumoDeReembolsos consumo) {
        this.consumo = consumo;
    }

    @KafkaListener(topics = "aportaya.aportes.reembolso_ejecutado", groupId = "${spring.application.name}-reembolsos")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        ReembolsoEjecutado reembolso = leer(registro);
        var salida = consumo.procesar(reembolso);
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "reembolso {} (pago {}) -> {}", reembolso.reembolsoId(), reembolso.pagoId(), salida.resultado());
    }

    static ReembolsoEjecutado leer(ConsumerRecord<String, String> registro) {
        try {
            var sobre = SobreDeEvento.de(registro);
            Moneda moneda = Moneda.valueOf(sobre.texto("moneda"));
            return new ReembolsoEjecutado(
                    sobre.eventoId(),
                    sobre.correlationId(),
                    sobre.uuid("reembolsoId"),
                    sobre.uuid("pagoId"),
                    sobre.uuid("obligacionId"),
                    sobre.uuid("grupoId"),
                    Dinero.de(sobre.texto("monto"), moneda),
                    sobre.texto("canal"));
        } catch (IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }
}
