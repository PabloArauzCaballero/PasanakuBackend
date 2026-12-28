package bo.aportaya.identidad.infraestructura;

import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/** Lee {@code identidad.rol.clase_catalogo} (E13): que roles son raiz y cuales estan duplicados lo dice el catalogo. */
public final class ClaseDeRol {

    private ClaseDeRol() {}

    /** La clase del rol, o null si no tiene. */
    public static String de(DSLContext dsl, UUID rolId) {
        return dsl.fetchOptional("SELECT clase_catalogo FROM identidad.rol WHERE id = ?", rolId)
                .map(f -> f.get(0, String.class))
                .orElse(null);
    }

    public static Set<String> codigosDe(DSLContext dsl, String clase) {
        return Set.copyOf(dsl.fetch("SELECT codigo FROM identidad.rol WHERE clase_catalogo = ?", clase)
                .getValues(0, String.class));
    }
}
