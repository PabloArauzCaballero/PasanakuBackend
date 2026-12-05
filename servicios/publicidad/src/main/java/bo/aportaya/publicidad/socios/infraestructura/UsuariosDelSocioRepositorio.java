package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code representante_socio_comercial} para CU-145 (lado publicidad). «Queda al menos un ADMIN» es una precondicion EN
 * LA ESCRITURA: antes de bajar o revocar a un ADMIN se bloquean (FOR UPDATE) los ADMIN activos del socio, y el UPDATE
 * solo toca la fila si queda otro: dos ADMIN que se bajan a la vez se serializan y uno recibe 0 filas (409 AP-CU145-04).
 * El id del vinculo se DERIVA de la clave de idempotencia (brecha L1-B4): la PK es la unicidad de la operacion.
 */
@Component
public class UsuariosDelSocioRepositorio {

    private static final String COLUMNAS =
            "SELECT id, socio_comercial_id, usuario_id, rol, estado, creado_en FROM publicidad.representante_socio_comercial";

    public Optional<VinculoDelSocio> porId(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(COLUMNAS + " WHERE id = ?::uuid", id).map(UsuariosDelSocioRepositorio::vinculo);
    }

    public Optional<VinculoDelSocio> deSocio(DSLContext dsl, UUID socioId, UUID representanteId) {
        return dsl.fetchOptional(
                        COLUMNAS + " WHERE id = ?::uuid AND socio_comercial_id = ?::uuid", representanteId, socioId)
                .map(UsuariosDelSocioRepositorio::vinculo);
    }

    public Optional<VinculoDelSocio> deUsuario(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOptional(
                        COLUMNAS + " WHERE socio_comercial_id = ?::uuid AND usuario_id = ?::uuid", socioId, usuarioId)
                .map(UsuariosDelSocioRepositorio::vinculo);
    }

    /** Los vinculos CON rol del socio, por fecha de alta e id (tope 100: la lista es corta por contrato). */
    public List<VinculoDelSocio> delSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        COLUMNAS
                                + " WHERE socio_comercial_id = ?::uuid AND rol IS NOT NULL ORDER BY creado_en, id LIMIT 100",
                        socioId)
                .map(UsuariosDelSocioRepositorio::vinculo);
    }

    /** Precondicion del primer ADMIN por el operador (A2-3): socio ACTIVO y al menos una publicacion cargada. */
    public boolean versionInicialLista(DSLContext dsl, UUID socioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.socio_comercial s")
                .where(
                        "s.id = ?::uuid AND s.estado = 'ACTIVO' AND EXISTS (SELECT 1 FROM publicidad.publicacion_comercial p"
                                + " WHERE p.socio_comercial_id = s.id)",
                        socioId));
    }

    /** Inserta el vinculo ACTIVO con su rol; 0 si la clave ya lo habia creado (ON CONFLICT por la PK). */
    public int vincular(
            DSLContext dsl, UUID id, UUID socioId, UUID usuarioId, String rol, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial
                    (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en)
                VALUES (?::uuid, ?::uuid, ?::uuid, 'ACTIVO', ?, ?::uuid, ?::timestamptz)
                ON CONFLICT (id) DO NOTHING
                """,
                id,
                socioId,
                usuarioId,
                rol,
                quien,
                ahora);
    }

    /** Un vinculo REVOCADO (o sin rol, de CU-139) vuelve ACTIVO con el rol nuevo. */
    public int reactivar(DSLContext dsl, UUID socioId, UUID usuarioId, String rol) {
        return dsl.execute(
                """
                UPDATE publicidad.representante_socio_comercial SET estado = 'ACTIVO', rol = ?
                 WHERE socio_comercial_id = ?::uuid AND usuario_id = ?::uuid AND (estado = 'REVOCADO' OR rol IS NULL)
                """,
                rol,
                socioId,
                usuarioId);
    }

    /** Bloquea los ADMIN activos del socio: serializa toda baja de un ADMIN (la precondicion va despues, en el UPDATE). */
    public void bloquearAdmins(DSLContext dsl, UUID socioId) {
        dsl.fetch(
                """
                SELECT id FROM publicidad.representante_socio_comercial
                 WHERE socio_comercial_id = ?::uuid AND estado = 'ACTIVO' AND rol = 'ADMIN' ORDER BY id FOR UPDATE
                """,
                socioId);
    }

    /** Cambia rol o estado si el vinculo esta ACTIVO y, si deja de ser ADMIN activo, queda otro ADMIN activo. */
    public int cambiar(DSLContext dsl, UUID socioId, UUID representanteId, String rol, String estado) {
        return dsl.execute(
                """
                UPDATE publicidad.representante_socio_comercial r SET rol = ?, estado = ?
                 WHERE r.id = ?::uuid AND r.socio_comercial_id = ?::uuid AND r.estado = 'ACTIVO'
                   AND (r.rol IS DISTINCT FROM 'ADMIN' OR (? = 'ADMIN' AND ? = 'ACTIVO')
                        OR EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial o
                                    WHERE o.socio_comercial_id = r.socio_comercial_id AND o.id <> r.id
                                      AND o.estado = 'ACTIVO' AND o.rol = 'ADMIN'))
                """,
                rol,
                estado,
                representanteId,
                socioId,
                rol,
                estado);
    }

    public boolean otrosVinculosActivos(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.representante_socio_comercial")
                .where("usuario_id = ?::uuid AND estado = 'ACTIVO' AND rol IS NOT NULL", usuarioId));
    }

    public List<MiSocio> misSocios(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        """
                        SELECT s.id, s.razon_social, s.logo_url, s.estado, r.rol
                          FROM publicidad.representante_socio_comercial r
                          JOIN publicidad.socio_comercial s ON s.id = r.socio_comercial_id
                         WHERE r.usuario_id = ?::uuid AND r.estado = 'ACTIVO' AND r.rol IS NOT NULL
                         ORDER BY s.razon_social, s.id LIMIT 50
                        """,
                        usuarioId)
                .map(r -> new MiSocio(
                        r.get(0, UUID.class),
                        r.get(1, String.class),
                        r.get(2, String.class),
                        r.get(3, String.class),
                        r.get(4, String.class)));
    }

    public Optional<String> estadoDelSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT estado FROM publicidad.socio_comercial WHERE id = ?::uuid", socioId)
                .map(r -> r.get(0, String.class));
    }

    private static VinculoDelSocio vinculo(Record r) {
        return new VinculoDelSocio(
                r.get("id", UUID.class),
                r.get("socio_comercial_id", UUID.class),
                r.get("usuario_id", UUID.class),
                r.get("rol", String.class),
                r.get("estado", String.class),
                r.get("creado_en", OffsetDateTime.class));
    }
}
