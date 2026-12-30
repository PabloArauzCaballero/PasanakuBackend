package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Novedad;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/** Un mensaje como el que publica el relevo del outbox, leido por el MISMO codigo que usa el oyente. */
public final class MovimientosDeEnsayo {

    private MovimientosDeEnsayo() {}

    public static Movimiento leer(String tema, UUID evento, UUID agregado, Instant cuando, String cuerpo) {
        return LecturaDeMovimientos.leer(registro(tema, evento, agregado, cuando, cuerpo));
    }

    public static Novedad leerExpediente(String tema, UUID evento, UUID agregado, Instant cuando, String cuerpo) {
        return LecturaDeExpedientes.leer(registro(tema, evento, agregado, cuando, cuerpo));
    }

    public static java.util.Optional<bo.aportaya.notificaciones.aplicacion.AvisoDeExpedienteAnulado.Anulacion>
            leerAnulacion(UUID evento, Instant cuando, String cuerpo) {
        return LecturaDeAnulaciones.leer(
                registro("garantia.atraso_desestimado", evento, UUID.randomUUID(), cuando, cuerpo));
    }

    /** Con la corrida que lo origino: dos eventos de la misma traen la misma. */
    public static Movimiento leer(
            String tema, UUID evento, UUID agregado, UUID correlacion, Instant cuando, String cuerpo) {
        var r = registro(tema, evento, agregado, cuando, cuerpo);
        r.headers().remove("correlation_id");
        r.headers().add("correlation_id", correlacion.toString().getBytes(StandardCharsets.UTF_8));
        return LecturaDeMovimientos.leer(r);
    }

    public static bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento leerResolucion(
            String tema, UUID evento, UUID agregado, Instant cuando, String cuerpo) {
        return LecturaDeResoluciones.leer(registro(tema, evento, agregado, cuando, cuerpo));
    }

    private static ConsumerRecord<String, String> registro(
            String tema, UUID evento, UUID agregado, Instant cuando, String cuerpo) {
        var r = new ConsumerRecord<>("aportaya." + tema, 0, 0L, agregado.toString(), cuerpo);
        r.headers().add("event_id", evento.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("occurred_at", cuando.toString().getBytes(StandardCharsets.UTF_8));
        r.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return r;
    }

    /** El hecho de que un incidente alcanzo a una persona; la clave del mensaje es el incidente. */
    public static Novedad leerAfectado(UUID evento, UUID incidente, Instant ocurrio, String cuerpo) {
        return LecturaDeAfectados.leer(registro("seguridad.titular_afectado", evento, incidente, ocurrio, cuerpo));
    }
}
