package bo.aportaya.auditoria.aplicacion;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-189 · Cuantos errores se aceptan por minuto: por sesion y en total. La ruta es publica y el identificador de sesion
 * lo inventa quien llama, asi que el tope por sesion frena a un cliente en bucle y el total, a quien cambia de sesion.
 *
 * <p>Vive en la memoria de la replica: con N replicas el tope es N veces mayor. Es un freno, no un contador exacto. El
 * mapa no crece sin limite: se vacia cada minuto y nunca tiene mas entradas que el tope total.
 */
final class TopeDeRecepcion {

    private static final Duration VENTANA = Duration.ofMinutes(1);

    private final int porSesion;
    private final int total;
    private final Map<UUID, Integer> sesiones = new HashMap<>();
    private Instant inicio = Instant.EPOCH;
    private int recibidos;

    TopeDeRecepcion(int porSesion, int total) {
        this.porSesion = porSesion;
        this.total = total;
    }

    /** {@code motivo}: {@code sesion}, un cliente en bucle; {@code total}, la replica llena, y ahi se pierden los de todos. */
    record Rechazo(String motivo, Duration espera) {}

    /** Vacio si entra; si no, por que y cuanto falta para que vuelva a entrar. */
    synchronized Optional<Rechazo> anotar(UUID sesion, Instant ahora) {
        if (!ahora.isBefore(inicio.plus(VENTANA))) {
            inicio = ahora;
            recibidos = 0;
            sesiones.clear();
        }
        int suyos = sesiones.getOrDefault(sesion, 0);
        if (recibidos >= total || suyos >= porSesion) {
            return Optional.of(new Rechazo(
                    recibidos >= total ? "total" : "sesion", Duration.between(ahora, inicio.plus(VENTANA))));
        }
        recibidos++;
        sesiones.put(sesion, suyos + 1);
        return Optional.empty();
    }
}
