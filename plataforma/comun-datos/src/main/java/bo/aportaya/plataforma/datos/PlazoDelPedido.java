package bo.aportaya.plataforma.datos;

import java.time.Duration;
import java.util.Optional;

/**
 * Hasta cuando puede confirmar algo el pedido que atiende este hilo. Quien espera la respuesta necesita saber desde cuando «no
 * figura» quiere decir que no paso. Sin plazo (un trabajo, un aviso) nada cambia.
 */
public final class PlazoDelPedido {

    private static final ThreadLocal<Long> LIMITE = new ThreadLocal<>();

    /** Un COMMIT que fallo despues de mandarse: la base pudo confirmarlo y perderse la respuesta. */
    private static final ThreadLocal<Boolean> SIN_SABER = new ThreadLocal<>();

    private PlazoDelPedido() {}

    /** Rige hasta {@link #cerrar()}. {@code desde} es un {@link System#nanoTime()}: el pedido pudo tomarse antes. */
    public static void abrir(long desde, Duration cuanto) {
        SIN_SABER.remove();
        LIMITE.set(desde + cuanto.toNanos());
    }

    /** Siempre, en un {@code finally}: el hilo atiende despues a otro pedido. */
    public static void cerrar() {
        LIMITE.remove();
        SIN_SABER.remove();
    }

    /** Lo que queda, cero o negativo si vencio; vacio si este hilo no tiene plazo. */
    public static Optional<Duration> restante() {
        return Optional.ofNullable(LIMITE.get()).map(limite -> Duration.ofNanos(limite - System.nanoTime()));
    }

    public static boolean vencido() {
        return restante().filter(queda -> !queda.isPositive()).isPresent();
    }

    /** No se sabe como termino: vencio, o un COMMIT quedo sin respuesta. */
    public static boolean sinSaber() {
        return vencido() || Boolean.TRUE.equals(SIN_SABER.get());
    }

    static void quedoSinSaber() {
        if (LIMITE.get() != null) {
            SIN_SABER.set(true);
        }
    }
}
