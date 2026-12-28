package bo.aportaya.auditoria.dominio;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Con quien se comparte un tablero (CU-241): quienes tienen el permiso del area, no una lista de personas. */
public enum AreaDeTablero {
    FINANCIERO,
    CONTABILIDAD,
    RIESGOS,
    CUMPLIMIENTO,
    OPERACIONES,
    SOPORTE,
    MARKETING,
    COMERCIAL,
    SISTEMAS;

    public String permiso() {
        return "TABLERO_" + name() + "_VER";
    }

    /** Las areas de indicadores que ve cualquiera de esa area. */
    public Set<String> duenos() {
        return AreasVisibles.de(permiso());
    }

    /** Que areas ven los indicadores de ese dueño: se le dice a quien comparte ANTES de elegir. */
    public static List<AreaDeTablero> queVen(String dueno) {
        return Arrays.stream(values()).filter(a -> a.duenos().contains(dueno)).toList();
    }

    /** Las areas de quien pregunta. Los cargos que ven todo ven lo compartido con cualquiera. */
    public static Set<AreaDeTablero> de(String rol, Set<String> permisos, Set<String> cargosQueVenTodo) {
        if (AreasVisibles.tieneCargo(rol, permisos, cargosQueVenTodo)) {
            return EnumSet.allOf(AreaDeTablero.class);
        }
        var suyas = EnumSet.noneOf(AreaDeTablero.class);
        Arrays.stream(values()).filter(a -> permisos.contains(a.permiso())).forEach(suyas::add);
        return suyas;
    }
}
