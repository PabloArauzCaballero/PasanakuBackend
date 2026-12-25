package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AnotarCuentaRestringida;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** {@code identidad} avisa que una cuenta quedo restringida o dejo de estarlo. */
@Component
public class ConsumidorDeCuentasRestringidasKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCuentasRestringidasKafka.class);

    private final AnotarCuentaRestringida anotar;

    public ConsumidorDeCuentasRestringidasKafka(AnotarCuentaRestringida anotar) {
        this.anotar = anotar;
    }

    @KafkaListener(
            topics = "aportaya.identidad.cuenta_restringida",
            groupId = "${spring.application.name}-cuentas-restringidas")
    public void alCambiar(ConsumerRecord<String, String> registro) {
        var c = LecturaDeMovimientos.cuerpo(registro);
        boolean restringida = LecturaDeExpedientes.booleano(c, "restringida");
        Instant desde;
        try {
            desde = Instant.parse(LecturaDeMovimientos.texto(c, "desde"));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("desde no se puede leer", ilegible);
        }
        boolean cambio = anotar.anotar(
                LecturaDeMovimientos.uuid(c, "usuarioId"),
                restringida,
                desde,
                ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("cuenta restringida {} -> {}", restringida, cambio ? "anotada" : "ya constaba");
    }
}
