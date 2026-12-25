package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code publicacion_comercial} + {@code pieza_creativa} para CU-147. Cada transicion lleva su precondicion EN LA
 * ESCRITURA ({@code UPDATE ... WHERE estado = <el que se leyo>}): de dos acciones simultaneas gana una y la otra toca 0
 * filas. PUBLICAR y REANUDAR exigen ademas la pieza APROBADA en el mismo UPDATE (R-PUB-04). El id del alta se DERIVA
 * de la clave de idempotencia (brecha L1-B3): la PK es la unicidad de la operacion.
 */
@Component
public class ProductosDelSocioRepositorio {

    private static final String PRODUCTO =
            """
            SELECT p.id, c.titulo, c.texto, c.url_recurso, p.precio, p.moneda, p.stock_total, p.stock_reservado,
                   p.entrega_estimada_dias, k.codigo AS categoria, p.estado, c.estado_moderacion,
                   (SELECT r.motivo FROM publicidad.revision_creativa r WHERE r.pieza_creativa_id = c.id
                     AND c.estado_moderacion = 'RECHAZADA' ORDER BY r.revisada_en DESC, r.id DESC LIMIT 1) AS motivo,
                   p.vigente_hasta, p.creada_en
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id
              LEFT JOIN publicidad.categoria_comercial k ON k.id = p.categoria_id
            """;

    public Optional<ProductoDelSocio> deSocio(DSLContext dsl, UUID socioId, UUID publicacionId) {
        return dsl.fetchOptional(
                        PRODUCTO + " WHERE p.id = ?::uuid AND p.socio_comercial_id = ?::uuid", publicacionId, socioId)
                .map(ProductosDelSocioRepositorio::producto);
    }

    /** Por fecha de alta descendente e id (desempate estable), desde el cursor. */
    public List<ProductoDelSocio> listar(
            DSLContext dsl, UUID socioId, String estado, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        PRODUCTO
                                + """
                                 WHERE p.socio_comercial_id = ?::uuid AND (?::text IS NULL OR p.estado = ?)
                                   AND (?::timestamptz IS NULL OR (p.creada_en, p.id) < (?::timestamptz, ?::uuid))
                                 ORDER BY p.creada_en DESC, p.id DESC LIMIT ?
                                """,
                        socioId,
                        estado,
                        estado,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(ProductosDelSocioRepositorio::producto);
    }

    public Optional<UUID> categoria(DSLContext dsl, String codigo) {
        return dsl.fetchOptional("SELECT id FROM publicidad.categoria_comercial WHERE codigo = ? AND activa", codigo)
                .map(r -> r.get(0, UUID.class));
    }

    public void crear(
            DSLContext dsl,
            UUID publicacionId,
            UUID piezaId,
            UUID socioId,
            UUID anuncianteId,
            ProductoDelSocio.Datos d,
            UUID categoriaId,
            OffsetDateTime vigenteHasta,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.pieza_creativa
                    (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en)
                VALUES (?::uuid, ?::uuid, ?, ?, ?, 'IMAGEN', 'PENDIENTE', ?::timestamptz)
                ON CONFLICT (id) DO NOTHING
                """,
                piezaId,
                anuncianteId,
                d.titulo(),
                d.texto(),
                ProductoDelSocio.SIN_IMAGEN,
                ahora);
        dsl.execute(
                """
                INSERT INTO publicidad.publicacion_comercial
                    (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias,
                     vigente_desde, vigente_hasta, estado, stock_total, creada_en)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?::uuid, ?, 'BOB', ?, ?::timestamptz, ?::timestamptz, 'BORRADOR', ?,
                        ?::timestamptz)
                ON CONFLICT (id) DO NOTHING
                """,
                publicacionId,
                socioId,
                piezaId,
                categoriaId,
                d.precio(),
                d.entregaEstimadaDias(),
                ahora,
                vigenteHasta,
                d.stock(),
                ahora);
    }

    /** Precio, stock, entrega, categoria y vigencia al instante, sobre un producto no RETIRADO. 0 si no aplica. */
    public int editarPublicacion(
            DSLContext dsl,
            UUID socioId,
            UUID publicacionId,
            BigDecimal precio,
            Integer stock,
            boolean cambiaStock,
            Integer entrega,
            UUID categoriaId,
            OffsetDateTime vigenteHasta,
            boolean cambiaVigencia) {
        return dsl.execute(
                """
                UPDATE publicidad.publicacion_comercial
                   SET precio = coalesce(?, precio),
                       stock_total = CASE WHEN ? THEN ? ELSE stock_total END,
                       entrega_estimada_dias = coalesce(?, entrega_estimada_dias),
                       categoria_id = coalesce(?::uuid, categoria_id),
                       vigente_hasta = CASE WHEN ? THEN ?::timestamptz ELSE vigente_hasta END
                 WHERE id = ?::uuid AND socio_comercial_id = ?::uuid AND estado <> 'RETIRADA'
                """,
                precio,
                cambiaStock,
                stock,
                entrega,
                categoriaId,
                cambiaVigencia,
                vigenteHasta,
                publicacionId,
                socioId);
    }

    /**
     * Titulo, texto o imagen: lo corregido vuelve a moderacion (PENDIENTE) y, si el producto estaba PUBLICADA, pasa a PAUSADA en
     * la misma transaccion (R-PUB-04: nada sin revision aprobada llega a la tienda; decision L1-A19).
     *
     * <p>Una pieza se revisa una sola vez (AP-CU112-01). Si ya la revisaron, lo corregido es OTRA pieza y la revisada queda
     * intacta con su revision: reescribirla la dejaba PENDIENTE para siempre. Si nadie la reviso, se edita la misma. Un
     * producto que ya habia quedado trabado asi se destraba con su proxima correccion.
     */
    public int editarContenido(
            DSLContext dsl, UUID socioId, UUID publicacionId, String titulo, String texto, String claveImagen) {
        // Primero el producto y despues su pieza: si otra correccion a la vez lo deja apuntando a otra pieza, la
        // consulta de
        // abajo ya la ve. En una sola sentencia no encontraba ninguna y la segunda correccion se rechazaba.
        dsl.execute("SELECT 1 FROM publicidad.publicacion_comercial WHERE id = ?::uuid FOR UPDATE", publicacionId);
        var pieza = dsl.fetchOptional(
                """
                SELECT c.id, c.estado_moderacion <> 'PENDIENTE'
                       OR EXISTS (SELECT 1 FROM publicidad.revision_creativa r WHERE r.pieza_creativa_id = c.id) AS revisada
                  FROM publicidad.publicacion_comercial p JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id
                 WHERE p.id = ?::uuid AND p.socio_comercial_id = ?::uuid AND p.estado <> 'RETIRADA'
                   FOR UPDATE OF p, c
                """,
                publicacionId,
                socioId);
        if (pieza.isEmpty()) {
            return 0;
        }
        UUID actual = pieza.get().get("id", UUID.class);
        UUID corregida = actual;
        if (pieza.get().get("revisada", Boolean.class)) {
            fijarEnLasComprasDeAntes(dsl, publicacionId, actual);
            corregida = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO publicidad.pieza_creativa
                        (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion)
                    SELECT ?::uuid, anunciante_id, coalesce(?, titulo), coalesce(?, texto), coalesce(?, url_recurso),
                           tipo_recurso, 'PENDIENTE'
                      FROM publicidad.pieza_creativa WHERE id = ?::uuid
                    """,
                    corregida,
                    titulo,
                    texto,
                    claveImagen,
                    actual);
        } else {
            dsl.execute(
                    """
                    UPDATE publicidad.pieza_creativa
                       SET titulo = coalesce(?, titulo), texto = coalesce(?, texto), url_recurso = coalesce(?, url_recurso)
                     WHERE id = ?::uuid
                    """,
                    titulo,
                    texto,
                    claveImagen,
                    actual);
        }
        return dsl.execute(
                """
                UPDATE publicidad.publicacion_comercial
                   SET pieza_creativa_id = ?::uuid, estado = CASE estado WHEN 'PUBLICADA' THEN 'PAUSADA' ELSE estado END
                 WHERE id = ?::uuid
                """,
                corregida,
                publicacionId);
    }

    /**
     * Las compras de antes de que se guardara la pieza se quedan con la que se vendia hasta esta correccion. Como sistema: la
     * politica de fila no le deja al negocio escribir una compra, y aca solo se completa el dato que falta.
     */
    private static void fijarEnLasComprasDeAntes(DSLContext dsl, UUID publicacionId, UUID piezaId) {
        Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                        UPDATE publicidad.compra_a_aliado SET pieza_creativa_id = ?::uuid
                         WHERE publicacion_comercial_id = ?::uuid AND pieza_creativa_id IS NULL
                        """,
                        piezaId,
                        publicacionId));
    }

    /** El estado del socio (para explicar por que una escritura condicionada no aplico). */
    public Optional<String> estadoDelSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetchOptional("SELECT estado FROM publicidad.socio_comercial WHERE id = ?::uuid", socioId)
                .map(r -> r.get(0, String.class));
    }

    /**
     * La transicion con la precondicion en la escritura: el estado leido, la pieza APROBADA y el socio ACTIVO cuando la
     * accion pone el producto a la venta (PUBLICAR/REANUDAR, R0-641 #3). Pausar o retirar se admite en cualquier estado.
     */
    public int transicion(
            DSLContext dsl, UUID socioId, UUID publicacionId, String desde, String hacia, boolean exigeAprobada) {
        return dsl.execute(
                """
                UPDATE publicidad.publicacion_comercial p SET estado = ?
                 WHERE p.id = ?::uuid AND p.socio_comercial_id = ?::uuid AND p.estado = ?
                   AND (NOT ? OR EXISTS (SELECT 1 FROM publicidad.pieza_creativa c
                                          WHERE c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'))
                   AND (NOT ? OR EXISTS (SELECT 1 FROM publicidad.socio_comercial s
                                          WHERE s.id = p.socio_comercial_id AND s.estado = 'ACTIVO'))
                """,
                hacia,
                publicacionId,
                socioId,
                desde,
                exigeAprobada,
                exigeAprobada);
    }

    private static ProductoDelSocio producto(Record r) {
        return new ProductoDelSocio(
                r.get("id", UUID.class),
                r.get("titulo", String.class),
                r.get("texto", String.class),
                r.get("url_recurso", String.class),
                r.get("precio", BigDecimal.class),
                r.get("moneda", String.class).trim(),
                r.get("stock_total", Integer.class),
                r.get("stock_reservado", Integer.class),
                r.get("entrega_estimada_dias", Integer.class),
                r.get("categoria", String.class),
                r.get("estado", String.class),
                r.get("estado_moderacion", String.class),
                r.get("motivo", String.class),
                r.get("vigente_hasta", OffsetDateTime.class),
                r.get("creada_en", OffsetDateTime.class));
    }
}
