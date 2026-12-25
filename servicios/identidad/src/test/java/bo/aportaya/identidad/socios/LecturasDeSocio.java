package bo.aportaya.identidad.socios;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** Lecturas de la base real que las pruebas de CU-145 usan para comprobar el efecto (roles, tokens, sesiones). */
abstract class LecturasDeSocio {

    protected static DSLContext dsl;

    protected static List<String> rolesVivos(UUID usuario) {
        return dsl.fetch(
                        """
                        SELECT r.codigo FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                        WHERE a.usuario_id = ? AND a.revocada_en IS NULL ORDER BY r.codigo
                        """,
                        usuario)
                .getValues(0, String.class);
    }

    protected static List<String> estadosDeTokensDeSocio(UUID usuario) {
        return dsl.fetch(
                        """
                        SELECT estado FROM identidad.token_verificacion
                        WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO' ORDER BY emitido_en
                        """,
                        usuario)
                .getValues(0, String.class);
    }

    protected static int sesionesVivas(UUID usuario) {
        return dsl.fetchCount(
                DSL.table("identidad.sesion"),
                DSL.field("usuario_id").eq(usuario).and(DSL.field("revocada_en").isNull()));
    }
}
