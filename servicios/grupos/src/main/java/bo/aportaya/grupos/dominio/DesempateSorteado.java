package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.SorteoVerificable;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * CU-137 · ADR-059 · Decision P-19 (Pablo, 2026-12-02): entre quienes NO tienen historial, el orden de cobro sale de un
 * sorteo verificable, no de la fecha de ingreso ni del numero de cupo, y el organizador no tiene posicion especial.
 *
 * <p>No es un mecanismo nuevo: es el mismo protocolo de CU-60/CU-61 ({@link SorteoVerificable}, una sola implementacion
 * compartida con {@code transparencia}). La semilla se compromete con la entropia del {@link SnapshotDeSorteo} (plantel,
 * calendario y reglas congelados), y el barajado es Fisher-Yates sembrado por la semilla sobre los cupos en orden de
 * numero.
 *
 * <p>Se baraja el plantel COMPLETO, no solo a quienes no tienen historial: asi el paquete publicado no dice quien no
 * tiene historial (regla 90.2.8), y la restriccion de una permutacion uniforme a un subconjunto es una permutacion
 * uniforme de ese subconjunto. {@link OrdenPorCalificacion} usa la posicion en esta permutacion solo para desempatar a
 * quienes no tienen historial.
 *
 * @param semilla la semilla revelada (publica una vez fijado el orden)
 * @param hashComprometido {@code SHA-256(semilla, entropias)} segun {@link SorteoVerificable}, en hexadecimal minuscula
 * @param entropias las entropias del compromiso, en orden (hoy, solo la del snapshot)
 * @param cuposEnOrden la permutacion de los cupos que salio
 */
public record DesempateSorteado(
        String semilla, String hashComprometido, List<String> entropias, List<UUID> cuposEnOrden) {

    /** El mismo metodo que publica CU-60 en {@code sorteo_turnos.algoritmo}. */
    public static final String ALGORITMO = "FISHER_YATES_SHA256";

    public DesempateSorteado {
        Objects.requireNonNull(semilla, "semilla");
        Objects.requireNonNull(hashComprometido, "hashComprometido");
        entropias = List.copyOf(entropias);
        cuposEnOrden = List.copyOf(cuposEnOrden);
    }

    /**
     * Sortea el plantel congelado.
     *
     * @throws bo.aportaya.plataforma.dominio.ErrorDeDominio si falta la semilla: sin semilla no hay sorteo que se pueda
     *     rehacer, y no se inventa una
     */
    public static DesempateSorteado sortear(String semilla, SnapshotDeSorteo snapshot) {
        List<String> entropias = List.of(snapshot.entropia());
        String hash = SorteoVerificable.hashDelCompromiso(semilla, entropias);
        return new DesempateSorteado(
                semilla, hash, entropias, SorteoVerificable.barajarDeterminista(semilla, snapshot.cuposEnOrden()));
    }

    /**
     * Lo que hace quien verifica desde afuera: el compromiso cierra con la semilla revelada y la permutacion publicada
     * es la que esa semilla produce sobre los cupos en orden de numero. Una semilla ausente o cambiada no verifica.
     */
    public static boolean verifica(
            String semilla,
            List<String> entropias,
            String hashComprometido,
            List<UUID> cuposPorNumero,
            List<UUID> publicado) {
        return SorteoVerificable.verificarCompromiso(semilla, entropias, hashComprometido)
                && SorteoVerificable.barajarDeterminista(semilla, cuposPorNumero)
                        .equals(publicado);
    }
}
