package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import java.time.OffsetDateTime;
import java.util.Collection;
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
 *
 * <p>La politica de fila de {@code representante_socio_comercial} niega por omision, tambien a su titular: cada consulta corre
 * como sistema, DESPUES de que el caso de uso autorizo al actor (que sigue constando). Sin esto, con el rol real del servicio
 * el portal no veia ningun negocio (E7, C13); lo prueba la suite de socios, que corre con {@code svc_publicidad}.
 */
@Component
public class UsuariosDelSocioRepositorio {

    private static final String COLUMNAS =
            """
            SELECT id, socio_comercial_id, usuario_id, rol, estado, creado_en, alcance_sucursales,
                   COALESCE(version, 0) AS version FROM publicidad.representante_socio_comercial
            """;
    private static final String QUITAR_PERMISOS =
            """
            UPDATE publicidad.permiso_usuario_socio SET revocado_por = ?::uuid, revocado_en = ?::timestamptz
             WHERE representante_socio_comercial_id = ?::uuid AND revocado_en IS NULL
               AND NOT (permiso = ANY (string_to_array(?, ',')))
            """;
    private static final String DAR_PERMISOS =
            """
            INSERT INTO publicidad.permiso_usuario_socio
                (representante_socio_comercial_id, permiso, otorgado_por, otorgado_en)
            SELECT ?::uuid, v, ?::uuid, ?::timestamptz FROM unnest(string_to_array(?, ',')) v
             WHERE NOT EXISTS (SELECT 1 FROM publicidad.permiso_usuario_socio x
                                WHERE x.representante_socio_comercial_id = ?::uuid AND x.permiso = v
                                  AND x.revocado_en IS NULL)
            """;
    private static final String QUITAR_SUCURSALES =
            """
            UPDATE publicidad.sucursal_usuario_socio SET revocado_por = ?::uuid, revocado_en = ?::timestamptz
             WHERE representante_socio_comercial_id = ?::uuid AND revocado_en IS NULL
               AND NOT (sucursal_id::text = ANY (string_to_array(?, ',')))
            """;
    private static final String DAR_SUCURSALES =
            """
            INSERT INTO publicidad.sucursal_usuario_socio
                (representante_socio_comercial_id, sucursal_id, otorgado_por, otorgado_en)
            SELECT ?::uuid, v::uuid, ?::uuid, ?::timestamptz FROM unnest(string_to_array(?, ',')) v
             WHERE NOT EXISTS (SELECT 1 FROM publicidad.sucursal_usuario_socio x
                                WHERE x.representante_socio_comercial_id = ?::uuid AND x.sucursal_id = v::uuid
                                  AND x.revocado_en IS NULL)
            """;

    public Optional<VinculoDelSocio> porId(DSLContext dsl, UUID id) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(COLUMNAS + " WHERE id = ?::uuid", id)
                .map(f -> vinculo(dsl, f)));
    }

    public Optional<VinculoDelSocio> deSocio(DSLContext dsl, UUID socioId, UUID representanteId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        COLUMNAS + " WHERE id = ?::uuid AND socio_comercial_id = ?::uuid", representanteId, socioId)
                .map(f -> vinculo(dsl, f)));
    }

    public Optional<VinculoDelSocio> deUsuario(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        COLUMNAS + " WHERE socio_comercial_id = ?::uuid AND usuario_id = ?::uuid", socioId, usuarioId)
                .map(f -> vinculo(dsl, f)));
    }

    /** Los vinculos CON rol del socio, por fecha de alta e id (tope 100: la lista es corta por contrato). */
    public List<VinculoDelSocio> delSocio(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        COLUMNAS
                                + " WHERE socio_comercial_id = ?::uuid AND rol IS NOT NULL ORDER BY creado_en, id LIMIT 100",
                        socioId)
                .map(f -> vinculo(dsl, f)));
    }

    /** Los vinculos ACTIVOS sin rol (anteriores a los roles del portal): no entran hasta que se les asigne uno. */
    public List<VinculoDelSocio> sinRol(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        COLUMNAS
                                + " WHERE socio_comercial_id = ?::uuid AND rol IS NULL AND estado = 'ACTIVO' ORDER BY creado_en, id LIMIT 100",
                        socioId)
                .map(f -> vinculo(dsl, f)));
    }

    /** Precondicion del primer ADMIN por el operador (E7): negocio aprobado y con su paquete habilitado. */
    public boolean listoParaAccesos(DSLContext dsl, UUID socioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.socio_comercial s")
                .where(
                        "s.id = ?::uuid AND s.estado = 'ACTIVO' AND EXISTS (SELECT 1 FROM publicidad.paquete_asignado_socio a"
                                + " WHERE a.socio_comercial_id = s.id AND a.vigente_hasta IS NULL)",
                        socioId));
    }

    /** Cuantos usuarios activos con acceso al portal tiene el negocio (contra el tope del paquete). */
    public int activos(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM publicidad.representante_socio_comercial
                         WHERE socio_comercial_id = ?::uuid AND estado = 'ACTIVO' AND rol IS NOT NULL
                        """,
                        socioId)
                .get(0, Integer.class));
    }

    /** Inserta el vinculo ACTIVO con su rol; 0 si la clave ya lo habia creado o si esa persona ya tiene
     * vinculo con el negocio (dos invitaciones a la vez). */
    public int vincular(
            DSLContext dsl, UUID id, UUID socioId, UUID usuarioId, AccesoDelSocio a, UUID quien, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                INSERT INTO publicidad.representante_socio_comercial
                    (id, socio_comercial_id, usuario_id, estado, rol, alcance_sucursales, registrado_por, creado_en, version)
                VALUES (?::uuid, ?::uuid, ?::uuid, 'ACTIVO', ?, ?, ?::uuid, ?::timestamptz, 0)
                ON CONFLICT DO NOTHING
                """,
                        id,
                        socioId,
                        usuarioId,
                        a.rol().name(),
                        a.todasLasSucursales() ? "TODAS" : "ELEGIDAS",
                        quien,
                        ahora));
    }

    /** Un vinculo REVOCADO (o sin rol, de CU-139) vuelve ACTIVO con el rol nuevo. */
    public int reactivar(DSLContext dsl, UUID socioId, UUID usuarioId, AccesoDelSocio a) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                UPDATE publicidad.representante_socio_comercial
                   SET estado = 'ACTIVO', rol = ?, alcance_sucursales = ?, version = COALESCE(version, 0) + 1
                 WHERE socio_comercial_id = ?::uuid AND usuario_id = ?::uuid AND (estado = 'REVOCADO' OR rol IS NULL)
                """,
                        a.rol().name(),
                        a.todasLasSucursales() ? "TODAS" : "ELEGIDAS",
                        socioId,
                        usuarioId));
    }

    /**
     * Bloquea los ADMIN activos del socio y los devuelve: serializa toda baja de un ADMIN (la precondicion va despues, en
     * el UPDATE).
     */
    public List<UUID> bloquearAdmins(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                        SELECT usuario_id FROM publicidad.representante_socio_comercial
                         WHERE socio_comercial_id = ?::uuid AND estado = 'ACTIVO' AND rol = 'ADMIN' ORDER BY id FOR UPDATE
                        """,
                        socioId)
                .map(f -> f.get(0, UUID.class)));
    }

    /**
     * Cambia rol, alcance o estado si el vinculo esta ACTIVO y nadie lo toco desde {@code version}. Si deja de ser ADMIN
     * activo tiene que quedar otro ADMIN de {@code conAcceso}: uno que ya puede entrar, no una invitacion sin abrir.
     */
    public int cambiar(
            DSLContext dsl,
            UUID socioId,
            VinculoDelSocio v,
            String rol,
            boolean todas,
            String estado,
            Collection<UUID> conAcceso,
            boolean exigirOtroAdmin) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                UPDATE publicidad.representante_socio_comercial r
                   SET rol = ?, alcance_sucursales = ?, estado = ?, version = COALESCE(r.version, 0) + 1
                 WHERE r.id = ?::uuid AND r.socio_comercial_id = ?::uuid AND r.estado = 'ACTIVO'
                   AND COALESCE(r.version, 0) = ?
                   AND (NOT ? OR r.rol IS DISTINCT FROM 'ADMIN' OR (? = 'ADMIN' AND ? = 'ACTIVO')
                        OR EXISTS (SELECT 1 FROM publicidad.representante_socio_comercial o
                                    WHERE o.socio_comercial_id = r.socio_comercial_id AND o.id <> r.id
                                      AND o.estado = 'ACTIVO' AND o.rol = 'ADMIN'
                                      AND o.usuario_id::text = ANY (string_to_array(?, ','))))
                """,
                        rol,
                        todas ? "TODAS" : "ELEGIDAS",
                        estado,
                        v.id(),
                        socioId,
                        v.version(),
                        exigirOtroAdmin,
                        rol,
                        estado,
                        conAcceso.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining(","))));
    }

    /** Deja vigentes exactamente esos permisos y sucursales; lo que sale queda revocado con su autor (R-PUB-33). */
    public void fijarAcceso(DSLContext dsl, UUID vinculo, AccesoDelSocio a, UUID quien, OffsetDateTime ahora) {
        String permisos = a.rol() == RolDelSocio.A_MEDIDA
                ? a.permisos().stream().map(Enum::name).collect(java.util.stream.Collectors.joining(","))
                : "";
        String sucursales =
                a.sucursales().stream().map(UUID::toString).collect(java.util.stream.Collectors.joining(","));
        fijar(dsl, QUITAR_PERMISOS, DAR_PERMISOS, vinculo, permisos, quien, ahora);
        fijar(dsl, QUITAR_SUCURSALES, DAR_SUCURSALES, vinculo, sucursales, quien, ahora);
    }

    /** Quita lo que ya no va y agrega lo que falta: lo que sigue igual conserva quien y cuando lo dio. */
    private static void fijar(
            DSLContext dsl, String quitar, String dar, UUID vinculo, String valores, UUID quien, OffsetDateTime ahora) {
        dsl.execute(quitar, quien, ahora, vinculo, valores);
        // Como sistema: la base mira de que negocio es el vinculo (R-PUB-33) y su politica de fila se lo oculta al
        // servicio.
        Datos.comoSistema(dsl, () -> dsl.execute(dar, vinculo, quien, ahora, valores, vinculo));
    }

    public boolean otrosVinculosActivos(DSLContext dsl, UUID usuarioId) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchExists(dsl.selectOne()
                        .from("publicidad.representante_socio_comercial")
                        .where("usuario_id = ?::uuid AND estado = 'ACTIVO' AND rol IS NOT NULL", usuarioId)));
    }

    public List<MiSocio> misSocios(DSLContext dsl, UUID usuarioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetch(
                        """
                        SELECT r.id, r.rol, r.alcance_sucursales, s.id AS socio_id, s.razon_social, s.logo_url, s.estado
                          FROM publicidad.representante_socio_comercial r
                          JOIN publicidad.socio_comercial s ON s.id = r.socio_comercial_id
                         WHERE r.usuario_id = ?::uuid AND r.estado = 'ACTIVO' AND r.rol IS NOT NULL
                         ORDER BY s.razon_social, s.id LIMIT 50
                        """,
                        usuarioId)
                .map(r -> new MiSocio(
                        r.get("socio_id", UUID.class),
                        r.get("razon_social", String.class),
                        r.get("logo_url", String.class),
                        r.get("estado", String.class),
                        VinculosDelSocioRepositorio.accesoDe(dsl, r).orElseThrow())));
    }

    public Optional<String> estadoDelSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT estado FROM publicidad.socio_comercial WHERE id = ?::uuid", socioId)
                .map(r -> r.get(0, String.class));
    }

    /** Frenado por cumplimiento (R-PUB-35). */
    public boolean frenado(DSLContext dsl, UUID socioId) {
        return dsl.fetchOne("SELECT publicidad.negocio_frenado(?::uuid) AS frenado", socioId)
                .get("frenado", Boolean.class);
    }

    private static VinculoDelSocio vinculo(DSLContext dsl, Record r) {
        return new VinculoDelSocio(
                r.get("id", UUID.class),
                r.get("socio_comercial_id", UUID.class),
                r.get("usuario_id", UUID.class),
                r.get("rol", String.class),
                r.get("estado", String.class),
                r.get("creado_en", OffsetDateTime.class),
                VinculosDelSocioRepositorio.accesoDe(dsl, r).orElse(null),
                r.get("version", Integer.class));
    }

    /** Las sucursales abiertas del negocio, en orden estable. */
    public List<UUID> sucursalesActivas(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        "SELECT id FROM publicidad.sucursal_socio WHERE socio_comercial_id = ?::uuid AND estado = 'ACTIVA' ORDER BY id",
                        socioId)
                .map(f -> f.get(0, UUID.class));
    }
}
