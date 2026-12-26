package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Cuantos ingresos, y operaciones parecidas, se atienden a la vez. Cuida dos cosas que se agotan con un pico corto:
 *
 * <ul>
 *   <li><b>La memoria.</b> Cada calculo de una clave ocupa mucha, fuera de Java.
 *   <li><b>Las conexiones.</b> Estas operaciones abren una transaccion dentro de otra: tienen una conexion y esperan la
 *       siguiente. Si entre todas las tienen todas, ninguna avanza. Cada una toma tantos turnos como conexiones pide de mas, y
 *       los turnos son menos que las conexiones: siempre queda una libre para que alguna termine.
 * </ul>
 *
 * <p>Quien no tiene turno espera un rato corto y, si no llega, recibe «proba de nuevo». Las cuentas de servicio tienen turnos
 * {@code reservados}: un pico de personas no las deja afuera.
 */
public final class TurnosDeCalculo {

    /** No es un intento fallido: no se llego a mirar la clave. */
    public static final CodigoError SIN_TURNO = CodigoError.de(4, 16);

    private static final int REINTENTAR_EN_SEGUNDOS = 5;

    public enum Quien {
        PERSONA,
        SERVICIO
    }

    private final Semaphore comunes;
    private final Semaphore reservados;
    private final int colaMaxima;
    private final Duration espera;
    private final AtomicInteger esperando = new AtomicInteger();
    /** Este hilo ya tiene turno. */
    private final ThreadLocal<Boolean> tomado = new ThreadLocal<>();

    /** @param simultaneos el tope total, con los {@code reservados} incluidos */
    public TurnosDeCalculo(int simultaneos, int reservados, int colaMaxima, Duration espera) {
        if (reservados < 1
                || simultaneos - reservados < 2
                || colaMaxima < 1
                || espera.isNegative()
                || espera.isZero()) {
            throw new IllegalStateException("aportaya.acceso.turnos: reservados mayor que cero, simultaneos al menos"
                    + " dos mas que reservados (hay operaciones que toman dos), cola y espera mayores que cero");
        }
        this.comunes = new Semaphore(simultaneos - reservados, true);
        this.reservados = new Semaphore(reservados, true);
        this.colaMaxima = colaMaxima;
        this.espera = espera;
    }

    /** Hace {@code trabajo} con {@code cuantos} turnos tomados de principio a fin. Dentro de otro turno, no pide nada. */
    public <T> T con(Quien quien, int cuantos, Supplier<T> trabajo) {
        if (tomado.get() != null) {
            return trabajo.get();
        }
        Semaphore de = tomar(quien, cuantos);
        tomado.set(Boolean.TRUE);
        try {
            return trabajo.get();
        } finally {
            tomado.remove();
            de.release(cuantos);
        }
    }

    /** El calculo de una clave. Todos pasan por aca: quien llega sin turno lo pide en el momento. */
    public <T> T calcular(Supplier<T> calculo) {
        return con(Quien.PERSONA, 1, calculo);
    }

    private Semaphore tomar(Quien quien, int cuantos) {
        if (quien == Quien.SERVICIO && comunes.tryAcquire(cuantos)) {
            return comunes;
        }
        Semaphore cola = quien == Quien.SERVICIO ? reservados : comunes;
        try {
            // Con lugar libre y nadie antes, no se hace cola: contarlo rechazaba a quien tenia turno.
            if (cola.tryAcquire(cuantos, 0, TimeUnit.MILLISECONDS) || esperarEnLaCola(quien, cola, cuantos)) {
                return cola;
            }
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
        }
        throw new ServicioNoDisponible(
                SIN_TURNO,
                "Hay mucha gente entrando a la vez. Proba de nuevo en unos segundos.",
                REINTENTAR_EN_SEGUNDOS);
    }

    /** La cola tiene fin: los hilos que esperan son los mismos que contestan todo lo demas. */
    private boolean esperarEnLaCola(Quien quien, Semaphore cola, int cuantos) throws InterruptedException {
        if (quien == Quien.SERVICIO) {
            return cola.tryAcquire(cuantos, espera.toMillis(), TimeUnit.MILLISECONDS);
        }
        try {
            return esperando.incrementAndGet() <= colaMaxima
                    && cola.tryAcquire(cuantos, espera.toMillis(), TimeUnit.MILLISECONDS);
        } finally {
            esperando.decrementAndGet();
        }
    }
}
