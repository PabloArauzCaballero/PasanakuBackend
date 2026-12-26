package bo.aportaya.plataforma.dominio;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Cuanta memoria pueden ocupar a la vez los archivos que se estan subiendo (condicion 127).
 *
 * <p>Limpiar una foto, calcularle la huella y mandarla al almacen necesita sus bytes enteros, y mas de una copia. Sin un
 * tope comun, lo que ocupa el proceso lo decide cuanta gente sube a la vez. Aca cada archivo reserva su lugar ANTES de
 * leerse; el que no entra espera sin ocupar nada, y si el lugar no llega sale como 503 reintentable.
 *
 * <p>Se pide una sola vez por subida y nunca dentro de una transaccion: quien espera no puede retener una conexion ni
 * otro lugar.
 */
public final class CupoDeMemoria {

    /** AP-CU00-05: hay demasiados archivos subiendo a la vez. */
    public static final CodigoError CODIGO = CodigoError.de(0, 5);

    /** Un tercio de la memoria del proceso para todas las subidas juntas. */
    public static final CupoDeMemoria DE_SUBIDAS =
            new CupoDeMemoria(Runtime.getRuntime().maxMemory() / 3, Duration.ofSeconds(15));

    /**
     * Lo recibido, lo que relee el almacen, lo limpio y lo que arma el cliente del almacen para mandarlo. Medido contra el
     * almacen real: unas 4,6 veces el peso del archivo.
     */
    static final int COPIAS = 5;

    private static final int KB = 1024;
    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final int total;
    private final Semaphore libre;
    private final Duration espera;

    public CupoDeMemoria(long bytes, Duration espera) {
        this.total = Math.clamp(bytes / KB, 1, Integer.MAX_VALUE);
        this.libre = new Semaphore(total, true);
        this.espera = espera;
    }

    /**
     * Corre {@code trabajo} con lugar para un archivo de ese peso. Uno que pide mas que el total, o que no dice cuanto
     * pesa (negativo), entra solo.
     */
    public <T> T con(long bytes, Supplier<T> trabajo) {
        int lugar = lugarPara(bytes);
        reservar(lugar);
        try {
            return trabajo.get();
        } finally {
            libre.release(lugar);
        }
    }

    private int lugarPara(long bytes) {
        if (bytes < 0 || bytes / KB >= total / COPIAS) {
            return total;
        }
        return (int) (bytes * COPIAS / KB) + 1;
    }

    private void reservar(int lugar) {
        try {
            if (!libre.tryAcquire(lugar, espera.toMillis(), TimeUnit.MILLISECONDS)) {
                throw sinLugar();
            }
        } catch (InterruptedException cortado) {
            Thread.currentThread().interrupt();
            throw sinLugar();
        }
    }

    private static ServicioNoDisponible sinLugar() {
        return new ServicioNoDisponible(
                CODIGO, "Hay muchos archivos subiendo a la vez. Probá de nuevo en un momento.", REINTENTAR_EN_SEGUNDOS);
    }
}
