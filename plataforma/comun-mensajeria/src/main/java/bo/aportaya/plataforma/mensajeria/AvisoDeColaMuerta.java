package bo.aportaya.plataforma.mensajeria;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;

/**
 * B-13 · que un mensaje llegue a la cola muerta se VE.
 *
 * <p>Envuelve al recuperador que publica en {@code <topico>.DLT}: despues de publicar, deja una linea WARN con
 * identificadores (topico, particion, offset, {@code event_id} y la CLASE del error; nunca el contenido ni el mensaje de
 * la excepcion, regla 90.2.1) y suma uno al contador {@code aportaya.kafka.cola_muerta{topico}}
 * ({@code aportaya_kafka_cola_muerta_total} en Prometheus). Se cuenta DESPUES de publicar: si publicar falla, el
 * contenedor lo vuelve a intentar y no se cuenta un mensaje que todavia no esta en la DLT.
 */
final class AvisoDeColaMuerta implements ConsumerRecordRecoverer {

    static final String METRICA = "aportaya.kafka.cola_muerta";
    static final String METRICA_FALLO = "aportaya.kafka.cola_muerta.fallo_publicacion";
    private static final Logger BITACORA = LoggerFactory.getLogger(AvisoDeColaMuerta.class);

    private final ConsumerRecordRecoverer publicar;
    private final MeterRegistry metricas;

    AvisoDeColaMuerta(ConsumerRecordRecoverer publicar, MeterRegistry metricas) {
        this.publicar = publicar;
        this.metricas = metricas;
    }

    @Override
    public void accept(ConsumerRecord<?, ?> registro, Exception error) {
        try {
            publicar.accept(registro, error);
        } catch (RuntimeException noSePudo) {
            // R12-01 (REV-12): si la DLT no existe (broker con auto.create=false) publicar falla y el contenedor vuelve
            // a buscar el registro. R12-20: se re-buscan TODAS las particiones del lote, asi que queda DETENIDO el
            // oyente entero (todos sus topicos), no solo esta particion. No se pierde el mensaje, pero la traba no
            // puede ser silenciosa: ERROR + contador propio, y se relanza para que el registro no se descarte.
            BITACORA.error(
                    "cola muerta: NO se pudo publicar en {}{} (particion {} offset {}; el oyente queda detenido hasta que exista):"
                            + " causa={}",
                    registro.topic(),
                    ConfiguracionMensajeria.SUFIJO_COLA_MUERTA,
                    registro.partition(),
                    registro.offset(),
                    causa(noSePudo));
            contar(METRICA_FALLO, registro.topic());
            throw noSePudo;
        }
        Header id = registro.headers().lastHeader("event_id");
        BITACORA.warn(
                "cola muerta: topico={} particion={} offset={} event_id={} causa={}",
                registro.topic(),
                registro.partition(),
                registro.offset(),
                // R12-13: el event_id va al log solo si es un UUID; un valor libre con saltos de linea forjaria lineas.
                id == null
                        ? "-"
                        : bo.aportaya.plataforma.dominio.Traza.canonico(new String(id.value(), StandardCharsets.UTF_8))
                                .orElse("invalido"),
                causa(error));
        contar(METRICA, registro.topic());
    }

    private void contar(String metrica, String topico) {
        if (metricas != null) {
            Counter.builder(metrica)
                    .description(
                            METRICA.equals(metrica)
                                    ? "Mensajes de Kafka que agotaron sus reintentos y quedaron en <topico>.DLT"
                                    : "Intentos fallidos de publicar en <topico>.DLT: el oyente queda detenido")
                    .tag("topico", topico)
                    .register(metricas)
                    .increment();
        }
    }

    /** La clase de la causa raiz: el contenedor envuelve la del listener en ListenerExecutionFailedException. */
    private static String causa(Throwable error) {
        Throwable t = error;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t.getClass().getSimpleName();
    }
}
