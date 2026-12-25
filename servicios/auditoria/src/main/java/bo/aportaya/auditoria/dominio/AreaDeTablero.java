package bo.aportaya.auditoria.dominio;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Con quien se comparte un tablero (CU-241): quienes tienen el permiso del area, no una lista de personas. */
public enum AreaDeTablero {
    FINANCIERO,
    COMERCIAL,
    SISTEMAS;

    private String permiso() {
        return "TABLERO_" + name() + "_VER";
    }

    /** Las familias de indicadores que ve cualquiera de esa area. */
    public Set<String> familias() {
        return FamiliasVisibles.para(permiso(), Set.of());
    }

    /** Que areas ven esa familia: se le dice a quien comparte ANTES de elegir. */
    public static List<AreaDeTablero> queVen(String familia) {
        return Arrays.stream(values())
                .filter(a -> a.familias().contains(familia))
                .toList();
    }

    /** Las areas de quien pregunta. Quien lee la auditoria ve lo de todas. */
    public static Set<AreaDeTablero> de(Set<String> permisos) {
        if (permisos.contains("AUDITORIA_LEER")) {
            return EnumSet.allOf(AreaDeTablero.class);
        }
        var suyas = EnumSet.noneOf(AreaDeTablero.class);
        Arrays.stream(values()).filter(a -> permisos.contains(a.permiso())).forEach(suyas::add);
        return suyas;
    }
}
