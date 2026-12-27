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

    /** AP-CU00-05: hay demasiados archivos a la vez, subiendo o entregandose. */
    public static final CodigoError CODIGO = CodigoError.de(0, 5);

    /** Un tercio de la memoria del proceso para todas las subidas juntas. */
    public static final CupoDeMemoria DE_SUBIDAS =
            new CupoDeMemoria(Runtime.getRuntime().maxMemory() / 3, PlazosDeSubida.ESPERA_DE_LUGAR);

    /**
     * Lo recibido, lo que relee el almacen, lo limpio y lo que arma el cliente del almacen para mandarlo. Medido contra el
     * almacen real: unas 4,6 veces el peso del archivo.
     */
    static final int COPIAS = 5;

    /**
     * Lo que se RECIBE a la vez. El servidor deja lo recibido en su carpeta temporal, que en el contenedor tambien es
     * memoria: un sexto, sin espera. Asi se acota ademas cuantos llegan a esperar {@link #DE_SUBIDAS}.
     */
    public static CupoDeMemoria deRecepcion() {
        return new CupoDeMemoria(Runtime.getRuntime().maxMemory() / 6, Duration.ZERO, 1, 1024 * 1024);
    }

    private static final int KB = 1024;
    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    private final int total;
    private final Semaphore libre;
    private final Duration espera;
    private final int copias;
    private final long minimo;

    public CupoDeMemoria(long bytes, Duration espera) {
        this(bytes, espera, COPIAS, 0);
    }

    /** @param minimo lo que se cuenta por un archivo mas chico: acota tambien cuantos hay, no solo cuanto pesan. */
    public CupoDeMemoria(long bytes, Duration espera, int copias, long minimo) {
        this.copias = copias;
        this.minimo = minimo;
        this.total = Math.clamp(bytes / KB, 1, Integer.MAX_VALUE);
        this.libre = new Semaphore(total, true);
        this.espera = espera;
    }

    /**
     * Corre {@code trabajo} con lugar para un archivo de ese peso. Uno que pide mas que el total, o que no dice cuanto
     * pesa (negativo), entra solo.
     */
    public <T> T con(long bytes, Supplier<T> trabajo) {
        Lugar tomado = tomar(bytes);
        try {
            return trabajo.get();
        } finally {
            tomado.close();
        }
    }

    /** Lugar para ese peso, que se devuelve al cerrarlo. Quien lo toma lo cierra siempre, una sola vez. */
    public Lugar tomar(long bytes) {
        int lugar = lugarPara(bytes < 0 ? bytes : Math.max(bytes, minimo));
        reservar(lugar);
        return () -> libre.release(lugar);
    }

    /**
     * Para lo que se sigue entregando despues de armarlo: el lugar lo cierra quien lo recibe. Si armarlo falla, tambien con un
     * {@link Error}, se devuelve aca.
     */
    public <T> T paraEntregar(long bytes, Armado<T> armado) throws Exception {
        Lugar lugar = tomar(bytes);
        boolean armada = false;
        try {
            T entrega = armado.con(lugar);
            armada = true;
            return entrega;
        } finally {
            if (!armada) {
                lugar.close();
            }
        }
    }

    /** Arma lo que se va a entregar. */
    @FunctionalInterface
    public interface Armado<T> {
        T con(Lugar lugar) throws Exception;
    }

    /** Lo reservado. */
    @FunctionalInterface
    public interface Lugar extends AutoCloseable {
        @Override
        void close();
    }

    private int lugarPara(long bytes) {
        if (bytes < 0 || bytes / KB >= total / copias) {
            return total;
        }
        return (int) (bytes * copias / KB) + 1;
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
                CODIGO, "Hay muchos archivos en curso. Probá de nuevo en un momento.", REINTENTAR_EN_SEGUNDOS);
    }
}
