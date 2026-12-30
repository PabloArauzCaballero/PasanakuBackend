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

    /** Clase de dato, cuantas filas quedan por hacer y la escritura que las deja hechas, con la misma condicion. */
    private record Paso(String clase, String contar, String borrar) {}

    private static final List<Paso> PASOS = List.of(
            new Paso(
                    "foto_de_perfil",
                    "SELECT count(*)::int FROM identidad.usuario WHERE id = ? AND url_avatar IS NOT NULL",
                    "UPDATE identidad.usuario SET url_avatar = NULL WHERE id = ? AND url_avatar IS NOT NULL"),
            new Paso(
                    "segundos_factores",
                    "SELECT count(*)::int FROM identidad.factor_mfa WHERE usuario_id = ? AND secreto_cifrado <> ''",
                    """
                    UPDATE identidad.factor_mfa SET secreto_cifrado = '', activo = FALSE, es_principal = FALSE
                     WHERE usuario_id = ? AND secreto_cifrado <> ''
                    """),
            new Paso(
                    "aviso_al_telefono",
                    """
                    SELECT count(*)::int FROM identidad.dispositivo
                     WHERE usuario_id = ? AND (token_push IS NOT NULL OR es_confiable OR revocado_en IS NULL)
                    """,
                    """
                    UPDATE identidad.dispositivo
                       SET token_push = NULL, es_confiable = FALSE, revocado_en = coalesce(revocado_en, now())
                     WHERE usuario_id = ? AND (token_push IS NOT NULL OR es_confiable OR revocado_en IS NULL)
                    """),
            new Paso(
                    "sesiones_abiertas",
                    "SELECT count(*)::int FROM identidad.sesion WHERE usuario_id = ? AND revocada_en IS NULL",
                    """
                    UPDATE identidad.sesion SET revocada_en = now(), motivo_revocacion = 'borrado de datos'
                     WHERE usuario_id = ? AND revocada_en IS NULL
                    """));

    /** Bloquea la fila de la persona: nada que la nombre por clave foranea se escribe mientras se decide. */
    public boolean bloquear(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOne("SELECT id FROM identidad.usuario WHERE id = ? FOR UPDATE", usuarioId) != null;
    }

    /** Lo de identidad que frena el borrado: medida en curso, bloqueo, restriccion o un cargo del personal. */
    public List<String> impedimentosPropios(DSLContext dsl, UUID usuarioId) {
        List<String> motivos = new ArrayList<>();
        if (existe(
                dsl,
                """
                SELECT EXISTS (SELECT 1 FROM identidad.expediente_medida_cuenta WHERE usuario_id = ?
                   AND estado NOT IN ('CUMPLIDA', 'DESESTIMADA', 'PRESCRITO', 'REVOCADA'))
                """,
                usuarioId)) {
            motivos.add("identidad:medida_en_curso");
        }
        if (existe(
                dsl,
                "SELECT EXISTS (SELECT 1 FROM identidad.bloqueo_cuenta WHERE usuario_id = ? AND liberada_en IS NULL)",
                usuarioId)) {
            motivos.add("identidad:bloqueo");
        }
        if (existe(
                dsl,
                """
                SELECT EXISTS (SELECT 1 FROM identidad.restriccion_usuario
                 WHERE usuario_id = ? AND (vigente_hasta IS NULL OR vigente_hasta > now()))
                """,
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
            conteos.put(p.clase(), dsl.fetchOne(p.contar(), usuarioId).get(0, Integer.class));
        }
        conteos.put(
                "claves_de_acceso",
                dsl.fetchOne(
                                """
                                SELECT (SELECT count(*) FROM identidad.credencial_acceso
                                         WHERE usuario_id = ? AND parametros_kdf->>'borrada' IS NULL)::int
                                     + (SELECT count(*) FROM identidad.historial_credencial h
                                         WHERE h.usuario_id = ? AND NOT EXISTS (
                                               SELECT 1 FROM identidad.credencial_acceso c
                                                WHERE c.usuario_id = h.usuario_id
                                                  AND c.parametros_kdf->>'borrada' IS NOT NULL))::int
                                """,
                                usuarioId,
                                usuarioId)
                        .get(0, Integer.class));
        return conteos;
    }

    /** Las claves de acceso se reemplazan por un resumen que nadie conoce; las filas quedan. */
    public Map<String, Integer> borrar(DSLContext dsl, UUID usuarioId, String hashQueNadieConoce) {
        Map<String, Integer> conteos = new LinkedHashMap<>();
        for (Paso p : PASOS) {
            conteos.put(p.clase(), dsl.execute(p.borrar(), usuarioId));
        }
        // El historial va primero: la marca de la clave vigente es lo que dice que ya se hizo.
        int anteriores = dsl.execute(
                """
                UPDATE identidad.historial_credencial h SET hash_contrasena = ?
                 WHERE h.usuario_id = ? AND NOT EXISTS (
                       SELECT 1 FROM identidad.credencial_acceso c
                        WHERE c.usuario_id = h.usuario_id AND c.parametros_kdf->>'borrada' IS NOT NULL)
                """,
                hashQueNadieConoce,
                usuarioId);
        int vigentes = dsl.execute(
                """
                UPDATE identidad.credencial_acceso
                   SET hash_contrasena = ?, parametros_kdf = '{"borrada": true}'::jsonb
                 WHERE usuario_id = ? AND parametros_kdf->>'borrada' IS NULL
                """,
                hashQueNadieConoce,
                usuarioId);
        conteos.put("claves_de_acceso", anteriores + vigentes);
        return conteos;
    }

    /** Si ese proceso ya dejo su constancia en ese modo (el outbox es el registro). */
    public boolean yaConstaba(DSLContext dsl, UUID procesoId, String modo) {
        return existe(
                dsl,
                """
                SELECT EXISTS (SELECT 1 FROM identidad.evento_dominio WHERE agregado_id = ?
                   AND tipo = 'identidad.borrado_ejecutado' AND payload ->> 'modo' = ?)
                """,
                procesoId,
                modo);
    }

    private static boolean existe(DSLContext dsl, String consulta, Object... parametros) {
        return dsl.fetchOne(consulta, parametros).get(0, Boolean.class);
    }
}
