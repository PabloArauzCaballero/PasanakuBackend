package bo.aportaya.plataforma.documentos;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Dos cupos distintos. El del servicio dura solo la generacion, que es lo que pide memoria y procesador: una descarga lenta no
 * deja sin PDF a los demas. El de cada persona dura hasta que termina de bajarlo, porque el PDF terminado queda en memoria: sin
 * eso, una sola podria juntar muchos sin bajar ninguno. Ninguno espera: se rechaza en el acto y se puede volver a pedir.
 */
final class TurnosDePdf {

    static final int A_LA_VEZ = 2;
    static final TurnosDePdf DEL_SERVICIO = new TurnosDePdf();

    private final Semaphore libres = new Semaphore(A_LA_VEZ);
    private final Set<UUID> personas = ConcurrentHashMap.newKeySet();

    <T> T unoPorPersona(UUID solicitante, Supplier<T> generarYEntregar) {
        if (!personas.add(solicitante)) {
            throw new DemasiadosDocumentosALaVez("Ya tenes un documento en curso: espera a que termine de bajar.");
        }
        try {
            return generarYEntregar.get();
        } finally {
            personas.remove(solicitante);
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
