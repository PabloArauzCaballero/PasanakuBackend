package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.ComisionDevueltaEvento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link ConsumoDeComisionDevuelta}: lee el sobre de {@code tarifas.comision_devuelta} y se lo
 * entrega. No decide nada. Un mensaje al que le falta una cabecera, la clave (la devolucion: el agregado del outbox de
 * tarifas) o un campo, con un id que no es UUID, un importe mal formado, una moneda desconocida o un {@code total} que no
 * es {@code true}/{@code false} se RECHAZA (excepcion): perder en silencio una devolucion deja el mayor declarando un
 * ingreso que ya no existe.
 *
 * <p>Va con la MISMA bandera que el asiento del devengo ({@code consumo-de-asientos.habilitado}): sin el devengo en el
 * mayor no hay nada que contra-asentar.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class ConsumidorDeComisionDevueltaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeComisionDevueltaKafka.class);

    private final ConsumoDeComisionDevuelta consumo;

    public ConsumidorDeComisionDevueltaKafka(ConsumoDeComisionDevuelta consumo) {
        this.consumo = consumo;
    }

    @KafkaListener(
            topics = {"aportaya.tarifas.comision_devuelta", "aportaya.tarifas.comision_devuelta.atrasados"},
            groupId = "${spring.application.name}-comision-devuelta")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        ComisionDevueltaEvento evento = leer(registro);
        var salida = consumo.procesar(evento);
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "devolucion de comision {} (devengo {}) -> {}",
                evento.devolucionId(),
                evento.devengoId(),
                salida.resultado());
    }

    static ComisionDevueltaEvento leer(ConsumerRecord<String, String> registro) {
        try {
            var sobre = SobreDeEvento.de(registro);
            if (registro.key() == null || registro.key().isBlank()) {
                throw new IllegalArgumentException("El evento no trae la clave de la devolucion");
            }
            String total = sobre.texto("total");
            if (!"true".equals(total) && !"false".equals(total)) {
                throw new IllegalArgumentException("El campo total no es true ni false");
            }
            Optional<Moneda> moneda = sobre.opcional("moneda").map(Moneda::valueOf);
            return new ComisionDevueltaEvento(
                    sobre.eventoId(),
                    sobre.correlationId(),
                    UUID.fromString(registro.key()),
                    sobre.uuid("devengoId"),
                    new BigDecimal(sobre.texto("monto")),
                    moneda,
                    Boolean.parseBoolean(total));
        } catch (IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }
}
