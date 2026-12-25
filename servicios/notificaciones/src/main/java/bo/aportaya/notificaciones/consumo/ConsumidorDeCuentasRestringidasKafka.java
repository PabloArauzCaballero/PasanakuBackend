package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AnotarCuentaRestringida;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** {@code identidad} avisa que una cuenta cambio de acceso por una medida. */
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
        // valueOf falla con IllegalArgumentException si no es uno de los tres: a la cola de fallos.
        var acceso = AccesoDeLaCuenta.valueOf(LecturaDeMovimientos.texto(c, "acceso"));
        Instant desde;
        try {
            desde = Instant.parse(LecturaDeMovimientos.texto(c, "desde"));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("desde no se puede leer", ilegible);
        }
        boolean cambio = anotar.anotar(
                LecturaDeMovimientos.uuid(c, "usuarioId"),
                acceso,
                desde,
                ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("acceso de una cuenta {} -> {}", acceso, cambio ? "anotada" : "ya constaba");
    }
}
