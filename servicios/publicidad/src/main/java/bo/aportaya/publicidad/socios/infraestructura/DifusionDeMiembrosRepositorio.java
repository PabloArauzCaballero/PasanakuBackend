package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los vinculos cuyo ultimo cambio todavia no se aviso (R-PUB-22). El contrato del evento solo conoce las tres plantillas:
 * quien tiene permisos a medida viaja como ATENCION si atiende el chat y como VENTAS (que no lo atiende) si no; y nadie lo
 * atiende si el paquete del negocio no incluye el chat (CU-175).
 */
@Component
public class DifusionDeMiembrosRepositorio {

    /**
     * Toma los pendientes; los que ya tomo otra corrida se saltean. Son dos consultas a proposito: con una sola, los permisos y
     * el paquete salian de la foto anterior al bloqueo, y un permiso recien quitado podia avisarse como vigente.
     */
    public List<Miembro> tomar(DSLContext dsl, int tope) {
        String tomados = String.join(
                ",",
                dsl.fetch(
                                """
                                SELECT r.id::text FROM publicidad.representante_socio_comercial r
                                 WHERE r.rol IS NOT NULL
                                   AND (r.version_difundida IS NULL OR r.version_difundida < coalesce(r.version, 0))
                                 ORDER BY r.id LIMIT ? FOR UPDATE SKIP LOCKED
                                """,
                                tope)
                        .map(f -> f.get(0, String.class)));
        if (tomados.isEmpty()) {
            return List.of();
        }
        return dsl.fetch(
                        """
                        SELECT r.id, r.socio_comercial_id, r.usuario_id, r.estado, coalesce(r.version, 0) AS version,
                               CASE WHEN EXISTS (SELECT 1 FROM publicidad.paquete_asignado_socio a
                                                   JOIN publicidad.paquete_socio p ON p.id = a.paquete_socio_id
                                                  WHERE a.socio_comercial_id = r.socio_comercial_id
                                                    AND a.vigente_hasta IS NULL AND NOT p.incluye_chat) THEN 'VENTAS'
                                    WHEN r.rol <> 'A_MEDIDA' THEN r.rol
                                    WHEN EXISTS (SELECT 1 FROM publicidad.permiso_usuario_socio x
                                                  WHERE x.representante_socio_comercial_id = r.id
                                                    AND x.permiso = 'CHAT_ATENDER' AND x.revocado_en IS NULL) THEN 'ATENCION'
                                    ELSE 'VENTAS' END AS rol
                          FROM publicidad.representante_socio_comercial r
                         WHERE r.id = ANY (string_to_array(?, ',')::uuid[])
                         ORDER BY r.id
                        """,
                        tomados)
                .map(f -> new Miembro(
                        f.get("id", UUID.class),
                        f.get("socio_comercial_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("rol", String.class),
                        "ACTIVO".equals(f.get("estado", String.class)),
                        f.get("version", Long.class)));
    }

    public void marcar(DSLContext dsl, Miembro m) {
        dsl.execute(
                "UPDATE publicidad.representante_socio_comercial SET version_difundida = ? WHERE id = ?::uuid",
                m.version(),
                m.id());
    }

    /** El paquete cambio: hay que volver a avisar el rol de todos, porque de el depende quien atiende el chat. */
    public void redifundir(DSLContext dsl, UUID socioId) {
        Datos.comoSistema(dsl, () -> subirVersion(dsl, socioId.toString()));
    }

    /** Lo mismo para todos los negocios que tienen ese paquete vigente, que quedan tomados: ninguno cambia de paquete en el medio. */
    public void redifundirPaquete(DSLContext dsl, UUID paqueteId) {
        String socios = String.join(
                ",",
                Datos.comoSistema(
                        dsl,
                        () -> dsl.fetch(
                                        """
                                        SELECT socio_comercial_id::text FROM publicidad.paquete_asignado_socio
                                         WHERE paquete_socio_id = ?::uuid AND vigente_hasta IS NULL ORDER BY id FOR UPDATE
                                        """,
                                        paqueteId)
                                .map(f -> f.get(0, String.class))));
        Datos.comoSistema(dsl, () -> subirVersion(dsl, socios));
    }

    /** Toma los vinculos por id antes de escribirlos: es el orden de quien cambia o quita un acceso, y asi no se traban. */
    private static int subirVersion(DSLContext dsl, String socios) {
        dsl.fetch(
                """
                SELECT id FROM publicidad.representante_socio_comercial
                 WHERE rol IS NOT NULL AND socio_comercial_id = ANY (string_to_array(?, ',')::uuid[])
                 ORDER BY id FOR UPDATE
                """,
                socios);
        return dsl.execute(
                """
                UPDATE publicidad.representante_socio_comercial SET version = coalesce(version, 0) + 1
                 WHERE rol IS NOT NULL AND socio_comercial_id = ANY (string_to_array(?, ',')::uuid[])
                """,
                socios);
    }

    public record Miembro(UUID id, UUID socioId, UUID usuarioId, String rol, boolean activo, long version) {}
}
