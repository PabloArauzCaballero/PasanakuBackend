package bo.aportaya.plataforma.documentos;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Dos cupos distintos. El del servicio dura solo la generacion, que es lo que pide memoria y procesador: una descarga lenta no
 * deja sin PDF a los demas. El de cada persona dura hasta que termina de bajarlo, porque el PDF terminado queda en memoria: sin
 * eso, una sola podria juntar muchos sin bajar ninguno. Ninguno espera: se rechaza en el acto y se puede volver a pedir.
 *
 * <p>Si a la persona se le corta la señal, el servidor tarda en enterarse. Por eso su cupo se vence solo a los
 * {@link #MAXIMO_BAJANDO}: la descarga que siga viva no se corta, pero ya puede pedir otra. Con {@link #VIVAS_POR_PERSONA} vivas no se le da ninguna
 * mas hasta que termine una: cada una tiene su PDF en memoria.
 */
final class TurnosDePdf {

    static final int A_LA_VEZ = 2;
    static final Duration MAXIMO_BAJANDO = Duration.ofSeconds(20);
    static final int VIVAS_POR_PERSONA = 3;
    static final TurnosDePdf DEL_SERVICIO = new TurnosDePdf(System::nanoTime);

    private final Semaphore libres = new Semaphore(A_LA_VEZ);
    private final Map<UUID, List<Turno>> personas = new ConcurrentHashMap<>();
    private final LongSupplier reloj;

    /** Se compara por identidad: quien termina tarde no suelta el turno que otro pedido ya tomo. */
    private static final class Turno {
        private volatile boolean bajando;
        private volatile long desde;
    }

    TurnosDePdf(LongSupplier reloj) {
        this.reloj = reloj;
    }

    private boolean vencido(Turno turno) {
        return turno.bajando && reloj.getAsLong() - turno.desde > MAXIMO_BAJANDO.toNanos();
    }

    /** @param generarYEntregar recibe lo que tiene que correr cuando termina de generar y empieza a entregar */
    <T> T unoPorPersona(UUID solicitante, Function<Runnable, T> generarYEntregar) {
        var mio = new Turno();
        List<Turno> suyos = personas.compute(solicitante, (id, vivos) -> {
            if (vivos == null) {
                return List.of(mio);
            }
            boolean puede = vivos.size() < VIVAS_POR_PERSONA && vivos.stream().allMatch(this::vencido);
            return puede ? Stream.concat(vivos.stream(), Stream.of(mio)).toList() : vivos;
        });
        if (!suyos.contains(mio)) {
            throw new DemasiadosDocumentosALaVez("Ya tenes un documento en curso: espera a que termine de bajar.");
        }
        try {
            return generarYEntregar.apply(() -> {
                mio.desde = reloj.getAsLong();
                mio.bajando = true;
            });
        } finally {
            personas.computeIfPresent(solicitante, (id, vivos) -> {
                List<Turno> quedan = vivos.stream().filter(t -> t != mio).toList();
                return quedan.isEmpty() ? null : quedan;
            });
        }
    }

    <T> T generando(Supplier<T> generar) {
        if (!libres.tryAcquire()) {
            throw new DemasiadosDocumentosALaVez("Se estan generando otros documentos: volve a pedirlo en un momento.");
        }
        try {
            return generar.get();
        } finally {
            libres.release();
        }
    }
}
