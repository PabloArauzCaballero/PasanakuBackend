package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.SolicitudDeFicha;
import bo.aportaya.identidad.dominio.SolicitudDeFicha.CuentaSinFicha;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code identidad.solicitud_de_ficha} y las cuentas internas sin ficha. */
@Component
public class SolicitudesDeFichaRepositorio {

    private static final int FILAS = 100;

    /** Con un cargo global vigente, sin contar las identidades de servicio ni el rol de la app. */
    private static final String SIN_FICHA =
            """
            SELECT u.id, u.nombres || ' ' || u.apellidos AS nombre, string_agg(r.codigo, ',' ORDER BY r.codigo) AS roles
              FROM identidad.usuario u
              JOIN identidad.asignacion_rol a ON a.usuario_id = u.id AND a.revocada_en IS NULL
                   AND (a.vigente_hasta IS NULL OR a.vigente_hasta > ?::timestamptz)
              JOIN identidad.rol r ON r.id = a.rol_id AND r.ambito = 'GLOBAL' AND r.departamento IS NOT NULL
                   AND r.codigo NOT LIKE 'SERVICIO\\_%'
             WHERE u.estado = 'ACTIVO'
               AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id)
               AND NOT EXISTS (SELECT 1 FROM identidad.cuenta_servicio s WHERE s.usuario_id = u.id)
            """;

    private static final String SOLICITUD =
            """
            SELECT s.id, s.usuario_id, u.nombres || ' ' || u.apellidos AS usuario_nombre, s.departamento, s.cargo, s.motivo,
                   s.estado, s.pedida_por, p.nombres || ' ' || p.apellidos AS pedida_por_nombre, s.pedida_en
              FROM identidad.solicitud_de_ficha s
              LEFT JOIN identidad.usuario u ON u.id = s.usuario_id
              LEFT JOIN identidad.usuario p ON p.id = s.pedida_por
            """;

    public List<CuentaSinFicha> sinFicha(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.fetch(SIN_FICHA + " GROUP BY u.id ORDER BY nombre, u.id LIMIT ?", ahora, FILAS)
                .map(SolicitudesDeFichaRepositorio::aCuenta);
    }

    public boolean leFaltaLaFicha(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.fetchOptional(SIN_FICHA + " AND u.id = ? GROUP BY u.id", ahora, usuarioId)
                .isPresent();
    }

    public List<SolicitudDeFicha> pendientes(DSLContext dsl) {
        return dsl.fetch(SOLICITUD + " WHERE s.estado = 'PENDIENTE' ORDER BY s.pedida_en, s.id LIMIT ?", FILAS)
                .map(SolicitudesDeFichaRepositorio::aSolicitud);
    }

    public Optional<SolicitudDeFicha> una(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(SOLICITUD + " WHERE s.id = ?", id).map(SolicitudesDeFichaRepositorio::aSolicitud);
    }

    public Optional<SolicitudDeFicha> pendienteDe(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(SOLICITUD + " WHERE s.usuario_id = ? AND s.estado = 'PENDIENTE'", usuarioId)
                .map(SolicitudesDeFichaRepositorio::aSolicitud);
    }

    /** @return vacio si ya habia una pendiente para esa cuenta: lo decide el indice unico. */
    public Optional<UUID> insertar(
            DSLContext dsl,
            UUID usuarioId,
            String departamento,
            String cargo,
            String motivo,
            UUID pedidaPor,
            OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        INSERT INTO identidad.solicitud_de_ficha
                               (usuario_id, departamento, cargo, motivo, estado, pedida_por, pedida_en)
                        VALUES (?, ?, ?, ?, 'PENDIENTE', ?, ?::timestamptz)
                        ON CONFLICT (usuario_id) WHERE (estado = 'PENDIENTE') DO NOTHING
                        RETURNING id
                        """,
                        usuarioId,
                        departamento,
                        cargo,
                        motivo,
                        pedidaPor,
                        ahora)
                .map(f -> f.get("id", UUID.class));
    }

    /** La precondicion va en la escritura: dos que resuelven a la vez, una sola gana. */
    public boolean resolver(DSLContext dsl, UUID id, String estado, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE identidad.solicitud_de_ficha
                           SET estado = ?, resuelta_por = ?, resuelta_en = ?::timestamptz, motivo_resolucion = ?
                         WHERE id = ? AND estado = 'PENDIENTE'
                        """,
                        estado,
                        quien,
                        ahora,
                        motivo,
                        id)
                == 1;
    }

    public void crearFicha(DSLContext dsl, SolicitudDeFicha s) {
        dsl.execute(
                "INSERT INTO identidad.usuario_interno (id, usuario_id, departamento, cargo) VALUES (gen_random_uuid(), ?, ?, ?)",
                s.usuarioId(),
                s.departamento(),
                s.cargo());
    }

    private static CuentaSinFicha aCuenta(Record f) {
        return new CuentaSinFicha(
                f.get("id", UUID.class),
                f.get("nombre", String.class),
                Arrays.asList(f.get("roles", String.class).split(",")));
    }

    private static SolicitudDeFicha aSolicitud(Record f) {
        return new SolicitudDeFicha(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                Optional.ofNullable(f.get("usuario_nombre", String.class)),
                f.get("departamento", String.class),
                f.get("cargo", String.class),
                f.get("motivo", String.class),
                f.get("estado", String.class),
                f.get("pedida_por", UUID.class),
                Optional.ofNullable(f.get("pedida_por_nombre", String.class)),
                f.get("pedida_en", OffsetDateTime.class));
    }
}
