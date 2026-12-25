package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/** Un mensaje como el que publica el relevo del outbox, leido por el MISMO codigo que usa el oyente. */
public final class MovimientosDeEnsayo {

    private MovimientosDeEnsayo() {}

    public static Movimiento leer(String tema, UUID evento, UUID agregado, Instant cuando, String cuerpo) {
        var r = new ConsumerRecord<>("aportaya." + tema, 0, 0L, agregado.toString(), cuerpo);
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("occurred_at", cuando.toString().getBytes(StandardCharsets.UTF_8));
        return LecturaDeMovimientos.leer(r);
    }
}
