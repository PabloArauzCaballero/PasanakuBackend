package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que {@code identidad} borra de una persona. No hay DELETE: las filas quedan sin el secreto ni la clave del archivo. Cada
 * condicion excluye lo ya borrado, asi que repetir no toca nada.
 */
@Component
public class BorradoDeDatosRepositorio {

    /** Clase de dato, tabla, que filas quedan por hacer y como quedan. */
    private record Paso(String clase, String tabla, String pendientes, String cambio) {}

    private static final List<Paso> PASOS = List.of(
            new Paso("foto_de_perfil", "identidad.usuario", "id = ? AND url_avatar IS NOT NULL", "url_avatar = NULL"),
            new Paso(
                    "segundos_factores",
                    "identidad.factor_mfa",
                    "usuario_id = ? AND secreto_cifrado <> ''",
                    "secreto_cifrado = '', activo = FALSE, es_principal = FALSE"),
            new Paso(
                    "aviso_al_telefono",
                    "identidad.dispositivo",
                    "usuario_id = ? AND (token_push IS NOT NULL OR es_confiable OR revocado_en IS NULL)",
                    "token_push = NULL, es_confiable = FALSE, revocado_en = coalesce(revocado_en, now())"),
            new Paso(
                    "sesiones_abiertas",
                    "identidad.sesion",
                    "usuario_id = ? AND revocada_en IS NULL",
                    "revocada_en = now(), motivo_revocacion = 'borrado de datos'"));

    /** Las claves de acceso se reemplazan por un resumen que nadie conoce: repetir las vuelve a reemplazar, sin contar. */
    private static final List<String> TABLAS_DE_CLAVES =
            List.of("identidad.credencial_acceso", "identidad.historial_credencial");

    /** Bloquea la fila de la persona: nada que la nombre por clave foranea se escribe mientras se decide. */
    public boolean bloquear(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOne("SELECT id FROM identidad.usuario WHERE id = ? FOR UPDATE", usuarioId) != null;
    }

    /** Lo de identidad que frena el borrado: medida en curso, bloqueo, restriccion o un cargo del personal. */
    public List<String> impedimentosPropios(DSLContext dsl, UUID usuarioId) {
        List<String> motivos = new ArrayList<>();
        if (existe(
                dsl,
                "identidad.expediente_medida_cuenta WHERE usuario_id = ? AND estado NOT IN"
                        + " ('CUMPLIDA', 'DESESTIMADA', 'PRESCRITO', 'REVOCADA')",
                usuarioId)) {
            motivos.add("identidad:medida_en_curso");
        }
        if (existe(dsl, "identidad.bloqueo_cuenta WHERE usuario_id = ? AND liberada_en IS NULL", usuarioId)) {
            motivos.add("identidad:bloqueo");
        }
        if (existe(
                dsl,
                "identidad.restriccion_usuario WHERE usuario_id = ? AND (vigente_hasta IS NULL OR vigente_hasta >"
                        + " now())",
                usuarioId)) {
            motivos.add("identidad:restriccion");
        }
        boolean conCargo = dsl
                .fetch(
                        """
                        SELECT r.codigo, r.ambito FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
                         WHERE a.usuario_id = ? AND a.revocada_en IS NULL
                           AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
                        """,
                        usuarioId)
                .stream()
                .anyMatch(r -> RolesParaPersonalInterno.admite(r.get(0, String.class), r.get(1, String.class)));
        if (conCargo) {
            motivos.add("identidad:cargo_del_personal");
        }
        return motivos;
    }

    public Optional<String> fotoDePerfil(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional("SELECT url_avatar FROM identidad.usuario WHERE id = ?", usuarioId)
                .map(f -> f.get(0, String.class))
                .filter(clave -> clave.startsWith("s3://"));
    }

    /** Cuantas filas quedan por hacer, sin tocar nada. */
    public Map<String, Integer> contar(DSLContext dsl, UUID usuarioId) {
        Map<String, Integer> conteos = new LinkedHashMap<>();
        for (Paso p : PASOS) {
            conteos.put(
                    p.clase(),
                    dsl.fetchOne("SELECT count(*)::int FROM " + p.tabla() + " WHERE " + p.pendientes(), usuarioId)
                            .get(0, Integer.class));
        }
        int claves = 0;
        for (String tabla : TABLAS_DE_CLAVES) {
            claves += dsl.fetchOne("SELECT count(*)::int FROM " + tabla + " WHERE usuario_id = ?", usuarioId)
                    .get(0, Integer.class);
        }
        conteos.put("claves_de_acceso", claves);
        return conteos;
    }

    public Map<String, Integer> borrar(DSLContext dsl, UUID usuarioId, String hashQueNadieConoce) {
        Map<String, Integer> conteos = new LinkedHashMap<>();
        for (Paso p : PASOS) {
            conteos.put(
                    p.clase(),
                    dsl.execute(
                            "UPDATE " + p.tabla() + " SET " + p.cambio() + " WHERE " + p.pendientes(), usuarioId));
        }
        int claves = 0;
        for (String tabla : TABLAS_DE_CLAVES) {
            claves += dsl.execute(
                    "UPDATE " + tabla + " SET hash_contrasena = ? WHERE usuario_id = ?", hashQueNadieConoce, usuarioId);
        }
        conteos.put("claves_de_acceso", claves);
        return conteos;
    }

    /** Si ese proceso ya dejo su constancia en ese modo (el outbox es el registro). */
    public boolean yaConstaba(DSLContext dsl, UUID procesoId, String modo) {
        return existe(
                dsl,
                "identidad.evento_dominio WHERE agregado_id = ? AND tipo = 'identidad.borrado_ejecutado'"
                        + " AND payload ->> 'modo' = ?",
                procesoId,
                modo);
    }

    private static boolean existe(DSLContext dsl, String desde, Object... parametros) {
        return dsl.fetchOne("SELECT EXISTS (SELECT 1 FROM " + desde + ")", parametros)
                .get(0, Boolean.class);
    }
}
