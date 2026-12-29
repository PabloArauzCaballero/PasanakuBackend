package bo.aportaya.identidad.dominio;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Nadie autoriza y ejecuta el mismo tipo de operacion ({@code R-SEG-04}).
 *
 * <p>Los pares NO viven en el codigo (F1.L4.M11): son dato de catalogo, la tabla {@code par_incompatible}, con FK a
 * {@code permiso}, de modo que un codigo inexistente no entra. Esta clase solo decide, con los pares que recibe; los lee
 * {@code AccesosRepositorio.paresIncompatibles}. La lista sembrada es la cerrada de P-3 (decision de Pablo, 2026-11-24).
 */
public final class SegregacionDeFunciones {

    /** Dos permisos que una misma persona no puede reunir. */
    public record Par(String uno, String otro, boolean admiteExcepcion) {

        /** Sin decirlo, un par no admite excepcion. */
        public Par(String uno, String otro) {
            this(uno, otro, false);
        }

        boolean loReune(Set<String> permisos) {
            return permisos.contains(uno) && permisos.contains(otro);
        }

        @Override
        public String toString() {
            return uno + " con " + otro;
        }
    }

    private SegregacionDeFunciones() {}

    /** El par en conflicto, si la combinacion resultante rompe la segregacion segun los pares del catalogo. */
    public static Optional<String> conflicto(Set<String> permisosResultantes, List<Par> pares) {
        return pares.stream()
                .filter(par -> par.loReune(permisosResultantes))
                .findFirst()
                .map(Par::toString);
    }

    /** Todos los pares que esa combinacion completa, no solo el primero. */
    public static List<Par> conflictos(Set<String> permisosResultantes, List<Par> pares) {
        return pares.stream().filter(par -> par.loReune(permisosResultantes)).toList();
    }

    /**
     * Si una excepcion temporal puede cubrir esos conflictos al sumar un rol con esos permisos: todos la admiten y
     * ninguno lo reune el rol solo (la excepcion es la del segundo rol).
     */
    public static boolean admitenExcepcion(List<Par> conflictos, Set<String> permisosDelRol) {
        return !conflictos.isEmpty()
                && conflictos.stream().allMatch(par -> par.admiteExcepcion() && !par.loReune(permisosDelRol));
    }

    public static boolean viola(Set<String> permisosResultantes, List<Par> pares) {
        return conflicto(permisosResultantes, pares).isPresent();
    }

    /**
     * Si el rechazo de la base es el de esta regla ({@code R-SEG-21}): dos cambios a la vez pasan los dos la comprobacion
     * del servicio y al segundo lo frena la base. Es la misma regla y sale con el mismo codigo.
     */
    public static boolean laFrenoLaBase(RuntimeException rechazo) {
        return String.valueOf(rechazo.getMessage()).contains("R-SEG-21: conflicto");
    }
}
