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

    // ---- fixtura sintetica

    protected static void personalInterno(UUID usuario) {
        dsl.execute(
                """
                INSERT INTO identidad.usuario_interno (id, usuario_id, departamento, cargo, debe_cambiar_contrasena)
                VALUES (gen_random_uuid(), ?, 'Sistemas', 'Analista', true)
                """,
                usuario);
    }

    protected static void totpConfirmado(UUID usuario) {
        dsl.execute(
                """
                INSERT INTO identidad.factor_mfa
                    (id, usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
                VALUES (gen_random_uuid(), ?, 'TOTP', 'cifrado', 1, true, true, now())
                """,
                usuario);
    }

    protected static UUID sesionAbierta(UUID usuario) {
        UUID dispositivo = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.dispositivo
                    (id, usuario_id, huella, plataforma, modelo, version_app, es_confiable, ultimo_uso_en)
                VALUES (?, ?, ?, 'ANDROID', 'prueba', '1.0', true, now())
                """,
                dispositivo,
                usuario,
                "huella-" + UUID.randomUUID());
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO identidad.sesion
                    (id, usuario_id, dispositivo_id, iniciada_en, ultima_actividad_en, expira_en, ip_origen)
                VALUES (?, ?, ?, now(), now(), now() + interval '12 hours', '127.0.0.1'::inet)
                """,
                id,
                usuario,
                dispositivo);
        return id;
    }
}
