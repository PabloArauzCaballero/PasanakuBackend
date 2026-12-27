package bo.aportaya.auditoria.dominio;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Que areas de indicadores puede ver quien pregunta (tableros por cargo, ADR-098). Pura. El area es el dueño de la
 * definicion ({@code dueno_familia}): la familia no distingue Contabilidad de Tesoreria ni Soporte de Cumplimiento.
 *
 * <p>La interfaz oculta las pestañas; esta clase es la que PROTEGE: el servidor filtra antes de responder (regla 95.6.1).
 * {@code AUDITORIA_LEER} ya no abre las areas: solo los cargos de Direccion y Auditoria ven todas, y se configuran.
 */
public final class AreasVisibles {

    public static final Set<String> TODAS = Set.of(
            "Tesorería",
            "Contabilidad",
            "Riesgos",
            "Cumplimiento",
            "Operaciones",
            "Soporte",
            "Marketing",
            "Comercial",
            "Plataforma");

    private static final Map<String, Set<String>> POR_PERMISO = Map.of(
            "TABLERO_FINANCIERO_VER", Set.of("Tesorería", "Contabilidad", "Riesgos"),
            "TABLERO_CONTABILIDAD_VER", Set.of("Contabilidad"),
            "TABLERO_RIESGOS_VER", Set.of("Riesgos"),
            "TABLERO_CUMPLIMIENTO_VER", Set.of("Cumplimiento"),
            "TABLERO_OPERACIONES_VER", Set.of("Operaciones"),
            "TABLERO_SOPORTE_VER", Set.of("Soporte"),
            "TABLERO_MARKETING_VER", Set.of("Marketing"),
            "TABLERO_COMERCIAL_VER", Set.of("Comercial"),
            "TABLERO_SISTEMAS_VER", Set.of("Plataforma"));

    private AreasVisibles() {}

    /** La union de lo que habilitan los permisos, o todas si el cargo es de los que ven todo. Vacia si nada habilita. */
    public static Set<String> para(String rol, Set<String> permisos, Set<String> cargosQueVenTodo) {
        if (veTodo(rol, permisos, cargosQueVenTodo)) {
            return TODAS;
        }
        var visibles = new TreeSet<String>();
        POR_PERMISO.forEach((permiso, areas) -> {
            if (permisos.contains(permiso)) {
                visibles.addAll(areas);
            }
        });
        return Set.copyOf(visibles);
    }

    /**
     * El {@code rol} de un operador real es BACKOFFICE u OPERADOR: el codigo de cada cargo vigente viaja entre sus
     * {@code permisos} (identidad, {@code EmitirAcceso}).
     */
    static boolean veTodo(String rol, Set<String> permisos, Set<String> cargosQueVenTodo) {
        return cargosQueVenTodo.contains(rol) || permisos.stream().anyMatch(cargosQueVenTodo::contains);
    }

    /** Las areas que habilita ese permiso solo. */
    public static Set<String> de(String permiso) {
        return POR_PERMISO.getOrDefault(permiso, Set.of());
    }
}
