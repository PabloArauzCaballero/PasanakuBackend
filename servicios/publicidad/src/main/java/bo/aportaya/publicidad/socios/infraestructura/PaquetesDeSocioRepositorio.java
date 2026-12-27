package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code paquete_socio}, sus categorias y {@code paquete_asignado_socio} (CU-175). Sin DELETE: una categoria que sale y una
 * asignacion que termina se marcan. La edicion lleva la version en el {@code WHERE} (R-PUB-31/32 las cumple la base).
 */
@Component
public class PaquetesDeSocioRepositorio {

    private static final String PAQUETE =
            """
            SELECT p.id, p.codigo, p.nombre, p.descripcion, p.max_productos, p.max_sucursales, p.max_usuarios,
                   p.incluye_chat, p.incluye_publicidad, p.incluye_importacion, p.todas_las_categorias, p.estado, p.version,
                   (SELECT count(*)::int FROM publicidad.paquete_asignado_socio a
                     WHERE a.paquete_socio_id = p.id AND a.vigente_hasta IS NULL) AS negocios,
                   (SELECT string_agg(c.codigo, ',') FROM publicidad.paquete_socio_categoria pc
                      JOIN publicidad.categoria_comercial c ON c.id = pc.categoria_id
                     WHERE pc.paquete_socio_id = p.id AND pc.retirada_en IS NULL) AS categorias
              FROM publicidad.paquete_socio p
            """;

    public List<PaqueteDeSocio> todos(DSLContext dsl) {
        return dsl.fetch(PAQUETE + " ORDER BY p.estado, p.nombre, p.id LIMIT 200")
                .map(PaquetesDeSocioRepositorio::paquete);
    }

    /**
     * Nadie edita el paquete mientras se lo habilita a un negocio. Sin esto, la edicion no veia ese negocio y la habilitacion
     * no veia la edicion: nadie volvia a avisar quien atiende el chat.
     */
    public void sostener(DSLContext dsl, UUID id) {
        dsl.fetch("SELECT id FROM publicidad.paquete_socio WHERE id = ?::uuid FOR SHARE", id);
    }

    public Optional<PaqueteDeSocio> porId(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(PAQUETE + " WHERE p.id = ?::uuid", id).map(PaquetesDeSocioRepositorio::paquete);
    }

    public void crear(DSLContext dsl, PaqueteDeSocio p, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.paquete_socio
                    (id, codigo, nombre, descripcion, max_productos, max_sucursales, max_usuarios, incluye_chat,
                     incluye_publicidad, incluye_importacion, todas_las_categorias, estado, version, creado_por, creado_en)
                VALUES (?::uuid, ?, ?, ?, ?::int, ?::int, ?::int, ?, ?, ?, ?, 'ACTIVO', 0, ?::uuid, ?::timestamptz)
                """,
                p.id(),
                p.codigo(),
                p.nombre(),
                p.descripcion(),
                p.maxProductos(),
                p.maxSucursales(),
                p.maxUsuarios(),
                p.incluyeChat(),
                p.incluyePublicidad(),
                p.incluyeImportacion(),
                p.todasLasCategorias(),
                quien,
                ahora);
    }

    /** 0 si otra persona lo edito primero. */
    public int editar(DSLContext dsl, PaqueteDeSocio p, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.paquete_socio
                   SET nombre = ?, descripcion = ?, max_productos = ?::int, max_sucursales = ?::int, max_usuarios = ?::int,
                       incluye_chat = ?, incluye_publicidad = ?, incluye_importacion = ?, todas_las_categorias = ?,
                       estado = ?, version = version + 1, actualizado_por = ?::uuid, actualizado_en = ?::timestamptz
                 WHERE id = ?::uuid AND version = ?
                """,
                p.nombre(),
                p.descripcion(),
                p.maxProductos(),
                p.maxSucursales(),
                p.maxUsuarios(),
                p.incluyeChat(),
                p.incluyePublicidad(),
                p.incluyeImportacion(),
                p.todasLasCategorias(),
                p.estado(),
                quien,
                ahora,
                p.id(),
                p.version());
    }

    /** Deja exactamente esas categorias. Devuelve cuantos codigos existen: si no son todos, alguno no es una categoria. */
    public int fijarCategorias(DSLContext dsl, UUID paqueteId, Set<String> codigos, OffsetDateTime ahora) {
        String lista = String.join(",", codigos);
        dsl.execute(
                """
                UPDATE publicidad.paquete_socio_categoria pc SET retirada_en = ?::timestamptz
                  FROM publicidad.categoria_comercial c
                 WHERE c.id = pc.categoria_id AND pc.paquete_socio_id = ?::uuid AND pc.retirada_en IS NULL
                   AND NOT (c.codigo = ANY (string_to_array(?, ',')))
                """,
                ahora,
                paqueteId,
                lista);
        dsl.execute(
                """
                INSERT INTO publicidad.paquete_socio_categoria (paquete_socio_id, categoria_id, agregada_en)
                SELECT ?::uuid, c.id, ?::timestamptz FROM publicidad.categoria_comercial c
                 WHERE c.codigo = ANY (string_to_array(?, ','))
                   AND NOT EXISTS (SELECT 1 FROM publicidad.paquete_socio_categoria pc
                                    WHERE pc.paquete_socio_id = ?::uuid AND pc.categoria_id = c.id AND pc.retirada_en IS NULL)
                """,
                paqueteId,
                ahora,
                lista,
                paqueteId);
        return dsl.fetchOne(
                        "SELECT count(*)::int FROM publicidad.categoria_comercial WHERE codigo = ANY (string_to_array(?, ','))",
                        lista)
                .get(0, Integer.class);
    }

    /** Como sistema: una persona del negocio solo ve su propio vinculo, y contaria un solo usuario. */
    public Optional<PaqueteDeSocio.Vigente> vigente(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                        SELECT paquete_socio_id, vigente_desde,
                               (SELECT count(*)::int FROM publicidad.publicacion_comercial p
                                 WHERE p.socio_comercial_id = a.socio_comercial_id AND p.estado <> 'RETIRADA') AS productos,
                               (SELECT count(*)::int FROM publicidad.representante_socio_comercial r
                                 WHERE r.socio_comercial_id = a.socio_comercial_id AND r.estado = 'ACTIVO'
                                   AND r.rol IS NOT NULL) AS usuarios
                          FROM publicidad.paquete_asignado_socio a
                         WHERE a.socio_comercial_id = ?::uuid AND a.vigente_hasta IS NULL
                        """,
                        socioId)
                .map(f -> new PaqueteDeSocio.Vigente(
                        porId(dsl, f.get("paquete_socio_id", UUID.class)).orElseThrow(),
                        f.get("vigente_desde", OffsetDateTime.class),
                        f.get("productos", Integer.class),
                        f.get("usuarios", Integer.class))));
    }

    /**
     * Bloquea la asignacion vigente: quien cuenta para sumar uno mas se ordena con los otros (R-PUB-32). Siempre el socio
     * ANTES que la asignacion, como al habilitar un paquete ({@link #estadoDelSocioBloqueado}): al reves, el alta pedia el
     * socio despues, por la clave foranea, y las dos operaciones se esperaban entre si. Como sistema: si la politica de filas
     * ocultara el socio, no se bloquearia nada.
     */
    public void bloquearVigente(DSLContext dsl, UUID socioId) {
        Datos.comoSistema(
                dsl,
                () -> dsl.fetch("SELECT id FROM publicidad.socio_comercial WHERE id = ?::uuid FOR KEY SHARE", socioId));
        dsl.fetch(
                """
                SELECT id FROM publicidad.paquete_asignado_socio
                 WHERE socio_comercial_id = ?::uuid AND vigente_hasta IS NULL FOR UPDATE
                """,
                socioId);
    }

    public Optional<String> estadoDelSocioBloqueado(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT estado FROM publicidad.socio_comercial WHERE id = ?::uuid FOR UPDATE", socioId)
                .map(f -> f.get(0, String.class));
    }

    public Optional<UUID> paqueteDeLaClave(DSLContext dsl, UUID socioId, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT paquete_socio_id FROM publicidad.paquete_asignado_socio
                         WHERE clave_idempotencia = ? AND socio_comercial_id = ?::uuid
                        """,
                        clave,
                        socioId)
                .map(f -> f.get(0, UUID.class));
    }

    public void asignar(
            DSLContext dsl,
            UUID socioId,
            UUID paqueteId,
            String motivo,
            String clave,
            UUID quien,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.paquete_asignado_socio SET vigente_hasta = ?::timestamptz
                 WHERE socio_comercial_id = ?::uuid AND vigente_hasta IS NULL
                """,
                ahora,
                socioId);
        dsl.execute(
                """
                INSERT INTO publicidad.paquete_asignado_socio
                    (socio_comercial_id, paquete_socio_id, asignado_por, motivo, clave_idempotencia, vigente_desde)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, ?::timestamptz)
                """,
                socioId,
                paqueteId,
                quien,
                motivo,
                clave,
                ahora);
    }

    private static PaqueteDeSocio paquete(Record f) {
        String categorias = f.get("categorias", String.class);
        return new PaqueteDeSocio(
                f.get("id", UUID.class),
                f.get("codigo", String.class),
                f.get("nombre", String.class),
                f.get("descripcion", String.class),
                f.get("max_productos", Integer.class),
                f.get("max_sucursales", Integer.class),
                f.get("max_usuarios", Integer.class),
                f.get("incluye_chat", Boolean.class),
                f.get("incluye_publicidad", Boolean.class),
                f.get("incluye_importacion", Boolean.class),
                f.get("todas_las_categorias", Boolean.class),
                categorias == null ? Set.of() : new TreeSet<>(List.of(categorias.split(","))),
                f.get("estado", String.class),
                f.get("version", Integer.class),
                f.get("negocios", Integer.class));
    }

    public List<PaqueteDeSocio.Categoria> categorias(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT codigo, nombre FROM publicidad.categoria_comercial WHERE activa ORDER BY orden, codigo LIMIT 200
                        """)
                .map(f -> new PaqueteDeSocio.Categoria(f.get("codigo", String.class), f.get("nombre", String.class)));
    }
}
