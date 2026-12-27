package bo.aportaya.auditoria.aplicacion;

import java.time.Instant;

/**
 * CU-189 · Cuantos envios se descartaron en la ultima hora, minuto a minuto. Un registro que descarta en silencio parece un
 * dia sin errores. Vive en la memoria de la replica, como {@link TopeDeRecepcion}: es un aviso, no una cuenta exacta.
 */
final class DescartesRecientes {

    private static final int MINUTOS = 60;

    private final int[] porMinuto = new int[MINUTOS];
    private long ultimoMinuto;

    synchronized void anotar(Instant ahora) {
        avanzar(ahora);
        porMinuto[(int) (ultimoMinuto % MINUTOS)]++;
    }

    synchronized int total(Instant ahora) {
        avanzar(ahora);
        int total = 0;
        for (int n : porMinuto) {
            total += n;
        }
        return total;
    }

    /** Vacia los minutos que pasaron desde la ultima vez; si paso mas de una hora, todos. */
    private void avanzar(Instant ahora) {
        long minuto = ahora.getEpochSecond() / 60;
        for (long m = Math.max(ultimoMinuto + 1, minuto - MINUTOS + 1); m <= minuto; m++) {
            porMinuto[(int) (m % MINUTOS)] = 0;
        }
        ultimoMinuto = Math.max(ultimoMinuto, minuto);
    }
}
