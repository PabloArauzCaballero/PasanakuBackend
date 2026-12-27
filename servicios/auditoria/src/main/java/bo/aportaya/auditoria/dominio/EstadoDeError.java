package bo.aportaya.auditoria.dominio;

import java.util.Map;
import java.util.Set;

/**
 * CU-190 · Los estados de un error agrupado y que cambios puede pedir una persona. A {@code REAPARECIO} no se llega a
 * mano: lo pone el sistema cuando un error resuelto vuelve desde una version que no lo habia mandado.
 */
public final class EstadoDeError {

    private static final Map<String, Set<String>> CAMBIOS = Map.of(
            "NUEVO", Set.of("EN_CURSO", "RESUELTO"),
            "REAPARECIO", Set.of("EN_CURSO", "RESUELTO"),
            "EN_CURSO", Set.of("RESUELTO"),
            "RESUELTO", Set.of("EN_CURSO"));

    private EstadoDeError() {}

    public static boolean admite(String desde, String hacia) {
        return CAMBIOS.getOrDefault(desde, Set.of()).contains(hacia);
    }
}
