package bo.aportaya.identidad.infraestructura;

import java.util.List;
import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Identidad no levanta si la base no puede decidir quien reune funciones incompatibles (R-SEG-21, ADR-095).
 *
 * <p>Los dos controles corren con los permisos de su dueno. Si a ese dueno lo alcanza la RLS se niegan a decidir y ningun rol
 * se puede asignar, tampoco el del alta de un cliente. Sin este aviso el servicio arrancaria sano y fallaria en cada alta.
 *
 * <p>Si la base no responde no se afirma nada y el arranque sigue: de eso ya avisa la salud del servicio, y el control de la
 * base rechaza por su cuenta. Corre antes de que el servicio se declare listo para recibir trafico.
 */
@Component
class ControlDeAccesosAlArrancar implements ApplicationRunner {

    private static final Logger BITACORA = LoggerFactory.getLogger(ControlDeAccesosAlArrancar.class);

    private static final String CONTROLES =
            """
            SELECT esperado.control || CASE
                     WHEN t.oid IS NULL THEN ' (no esta activo: falta aplicar el esquema)'
                     ELSE ' (su dueno ' || r.rolname || ' necesita BYPASSRLS)' END
              FROM (VALUES ('fn_seg_asignacion_sin_conflicto', 'asignacion_rol'),
                           ('fn_seg_permiso_de_rol_sin_conflicto', 'rol_permiso')) AS esperado (control, tabla)
              LEFT JOIN (pg_trigger t
                         JOIN pg_class c ON c.oid = t.tgrelid
                         JOIN pg_namespace n ON n.oid = c.relnamespace AND n.nspname = 'identidad'
                         JOIN pg_proc p ON p.oid = t.tgfoid
                         JOIN pg_roles r ON r.oid = p.proowner)
                ON p.proname = esperado.control AND c.relname = esperado.tabla AND t.tgenabled IN ('O', 'A')
             WHERE t.oid IS NULL OR NOT (r.rolsuper OR r.rolbypassrls)
             ORDER BY 1
            """;

    private final DSLContext dsl;

    ControlDeAccesosAlArrancar(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        List<String> problemas;
        try {
            problemas = problemas(dsl);
        } catch (DataAccessException | org.springframework.dao.DataAccessException sinBase) {
            BITACORA.error(
                    "No se pudo comprobar el control de funciones incompatibles (R-SEG-21): la base no respondio");
            return;
        }
        if (!problemas.isEmpty()) {
            throw new IllegalStateException(
                    "R-SEG-21: la base no puede decidir quien reune funciones incompatibles, asi que no se podria asignar ningun rol: "
                            + String.join("; ", problemas));
        }
    }

    static List<String> problemas(DSLContext dsl) {
        return dsl.fetch(CONTROLES).getValues(0, String.class);
    }
}
