package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.dominio.CursorDelCatalogo;
import bo.aportaya.publicidad.dominio.OrdenDelCatalogo;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * El catalogo de aliados (CORR-C H4, ampliado por CU-140): solo lectura de lo que esta a la venta.
 *
 * <p>A la venta = publicacion PUBLICADA y vigente, de un socio ACTIVO, con su pieza APROBADA
 * (R-PUB-04) y subida por un anunciante ACTIVO de ESE mismo socio: un socio no puede vender con
 * la pieza de otro. No se lee el documento ni el contacto del socio: lo que no se lee no se puede
 * filtrar por error a la respuesta. El nombre que se devuelve es la razon social del socio verificado
 * (CU-110), no un nombre comercial: la boveda no modela ese dato todavia (REV-C R-C-11).
 *
 * <p>CU-140 (R-PUB-09): la busqueda usa EXACTAMENTE la expresion de los indices trigram
 * ({@code ix_pieza_creativa_busqueda}, {@code ix_socio_comercial_busqueda}); otra expresion no los usa. Cada
 * busqueda va en su propia subconsulta para que el planificador pueda usar el indice de su tabla. El orden sale de
 * {@link OrdenDelCatalogo} por un {@code switch}: la entrada nunca llega al SQL como texto. La calificacion cuenta
 * solo resenas {@code PUBLICADA}; {@code promedio_orden} es el mismo numero que {@link CalificacionAgregada} muestra
 * (un decimal, {@code round} de PostgreSQL = HALF_UP para positivos), -1 sin resenas.
 */
@Component
public class CatalogoDeAliadosRepositorio {

    private static final String A_LA_VENTA =
            """
            SELECT p.id, p.socio_comercial_id, s.razon_social, s.logo_url, c.titulo, c.texto,
                   CASE WHEN c.tipo_recurso = 'IMAGEN' THEN c.url_recurso END AS imagen_url,
                   p.precio, p.moneda, p.entrega_estimada_dias, p.vigente_desde, p.vigente_hasta,
                   cat.codigo AS categoria_codigo, cat.nombre AS categoria_nombre,
                   r.uno, r.dos, r.tres, r.cuatro, r.cinco, r.cantidad,
                   CASE WHEN r.cantidad > 0 THEN round(r.suma::numeric / r.cantidad, 1) ELSE -1 END AS promedio_orden
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.socio_comercial s
                ON s.id = p.socio_comercial_id AND s.estado = 'ACTIVO'
              JOIN publicidad.pieza_creativa c
                ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
              JOIN publicidad.anunciante a
                ON a.id = c.anunciante_id AND a.estado = 'ACTIVO'
               AND a.socio_comercial_id = p.socio_comercial_id
              LEFT JOIN publicidad.categoria_comercial cat ON cat.id = p.categoria_id
             CROSS JOIN LATERAL (
                   SELECT count(*) FILTER (WHERE rc.estrellas_producto = 1) AS uno,
                          count(*) FILTER (WHERE rc.estrellas_producto = 2) AS dos,
                          count(*) FILTER (WHERE rc.estrellas_producto = 3) AS tres,
                          count(*) FILTER (WHERE rc.estrellas_producto = 4) AS cuatro,
                          count(*) FILTER (WHERE rc.estrellas_producto = 5) AS cinco,
                          count(*) AS cantidad,
                          coalesce(sum(rc.estrellas_producto), 0) AS suma
                     FROM publicidad.resena_compra rc
                    WHERE rc.publicacion_comercial_id = p.id
                      AND rc.estado_moderacion = 'PUBLICADA') r
             WHERE p.estado = 'PUBLICADA'
               AND p.vigente_desde <= ?::timestamptz
               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)""";

    /** R-PUB-09 · la expresion de cada indice, tal cual; el patron ya viene escapado ({@code %}, {@code _}). */
    private static final String BUSQUEDA =
            """
             AND (p.pieza_creativa_id IN (
                      SELECT pc.id FROM publicidad.pieza_creativa pc
                       WHERE publicidad.normalizar_busqueda(pc.titulo || ' ' || coalesce(pc.texto, ''))
                             LIKE '%' || publicidad.normalizar_busqueda(?) || '%')
                  OR p.socio_comercial_id IN (
                      SELECT sc.id FROM publicidad.socio_comercial sc
                       WHERE publicidad.normalizar_busqueda(sc.razon_social)
                             LIKE '%' || publicidad.normalizar_busqueda(?) || '%')
                  OR p.categoria_id IN (
                      SELECT cc.id FROM publicidad.categoria_comercial cc
                       WHERE publicidad.normalizar_busqueda(cc.nombre)
                             LIKE '%' || publicidad.normalizar_busqueda(?) || '%'))""";

    /** Pagina del catalogo de 1.1.0: de la mas nueva a la mas vieja (vigente_desde, id), R-PUB-07. */
    public List<Publicacion> pagina(
            DSLContext dsl,
            OffsetDateTime ahora,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int limite) {
        Optional<List<Object>> posicion = antesDe.isPresent() && antesDeId.isPresent()
                ? Optional.of(List.of(antesDe.get(), antesDeId.get()))
                : Optional.empty();
        return buscar(dsl, ahora, Filtros.ninguno(), OrdenDelCatalogo.RECIENTES, posicion, limite);
    }

    /**
     * CU-140 · la pagina con filtros, en el orden de la lista blanca y despues de {@code posicion} (las claves de
     * {@link CursorDelCatalogo}, en el orden que ese orden declara).
     */
    public List<Publicacion> buscar(
            DSLContext dsl,
            OffsetDateTime ahora,
            Filtros filtros,
            OrdenDelCatalogo orden,
            Optional<List<Object>> posicion,
            int limite) {
        var parametros = new ArrayList<Object>(List.of(ahora, ahora));
        var sql = new StringBuilder("SELECT * FROM (").append(A_LA_VENTA);
        filtros.patron().ifPresent(patron -> {
            sql.append(BUSQUEDA);
            parametros.add(patron);
            parametros.add(patron);
            parametros.add(patron);
        });
        filtros.categoriaId().ifPresent(id -> {
            sql.append(" AND p.categoria_id = ?::uuid");
            parametros.add(id);
        });
        filtros.socioId().ifPresent(id -> {
            sql.append(" AND p.socio_comercial_id = ?::uuid");
            parametros.add(id);
        });
        filtros.precioMin().ifPresent(min -> {
            sql.append(" AND p.precio >= ?::numeric");
            parametros.add(min);
        });
        filtros.precioMax().ifPresent(max -> {
            sql.append(" AND p.precio <= ?::numeric");
            parametros.add(max);
        });
        filtros.entregaMaxDias().ifPresent(dias -> {
            sql.append(" AND p.entrega_estimada_dias <= ?");
            parametros.add(dias);
        });
        sql.append("\n) t WHERE TRUE");
        filtros.calificacionMin().ifPresent(min -> {
            sql.append(" AND t.promedio_orden >= ?::numeric");
            parametros.add(min);
        });
        posicion.ifPresent(claves -> {
            sql.append(" AND ").append(despuesDe(orden));
            parametros.addAll(claves);
        });
        sql.append(" ORDER BY ").append(ordenarPor(orden)).append(" LIMIT ?");
        parametros.add(limite);
        return dsl.fetch(sql.toString(), parametros.toArray()).map(CatalogoDeAliadosRepositorio::publicacion);
    }

    /** Una publicacion, solo si esta a la venta ahora. */
    public Optional<Publicacion> una(DSLContext dsl, UUID publicacionId, OffsetDateTime ahora) {
        return Optional.ofNullable(dsl.fetchOne(A_LA_VENTA + " AND p.id = ?::uuid", ahora, ahora, publicacionId))
                .map(CatalogoDeAliadosRepositorio::publicacion);
    }

    /** Lista blanca → SQL fijo. La entrada de la persona nunca llega aca como texto. */
    private static String ordenarPor(OrdenDelCatalogo orden) {
        return switch (orden) {
            case RECIENTES -> "t.vigente_desde DESC, t.id DESC";
            case PRECIO_ASC -> "t.precio ASC, t.id ASC";
            case PRECIO_DESC -> "t.precio DESC, t.id DESC";
            case MEJOR_CALIFICADOS -> "t.promedio_orden DESC, t.cantidad DESC, t.id DESC";
        };
    }

    /** La fila siguiente a la del cursor, con la misma direccion que {@link #ordenarPor}. */
    private static String despuesDe(OrdenDelCatalogo orden) {
        return switch (orden) {
            case RECIENTES -> "(t.vigente_desde, t.id) < (?::timestamptz, ?::uuid)";
            case PRECIO_ASC -> "(t.precio, t.id) > (?::numeric, ?::uuid)";
            case PRECIO_DESC -> "(t.precio, t.id) < (?::numeric, ?::uuid)";
            case MEJOR_CALIFICADOS -> "(t.promedio_orden, t.cantidad, t.id) < (?::numeric, ?::bigint, ?::uuid)";
        };
    }

    private static Publicacion publicacion(Record f) {
        return new Publicacion(
                f.get("id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("razon_social", String.class),
                f.get("logo_url", String.class),
                f.get("titulo", String.class),
                f.get("texto", String.class),
                f.get("imagen_url", String.class),
                f.get("precio", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("entrega_estimada_dias", Integer.class),
                f.get("vigente_desde", OffsetDateTime.class),
                f.get("vigente_hasta", OffsetDateTime.class),
                f.get("categoria_codigo", String.class),
                f.get("categoria_nombre", String.class),
                new CalificacionAgregada(
                        f.get("uno", Long.class),
                        f.get("dos", Long.class),
                        f.get("tres", Long.class),
                        f.get("cuatro", Long.class),
                        f.get("cinco", Long.class)),
                f.get("promedio_orden", BigDecimal.class));
    }

    /**
     * Los filtros de CU-140 ya validados por el caso de uso. {@code patron} es el texto de la persona con {@code \},
     * {@code %} y {@code _} escapados: la base lo normaliza con la misma funcion del indice.
     */
    public record Filtros(
            Optional<String> patron,
            Optional<UUID> categoriaId,
            Optional<UUID> socioId,
            Optional<BigDecimal> precioMin,
            Optional<BigDecimal> precioMax,
            Optional<Integer> entregaMaxDias,
            Optional<Integer> calificacionMin) {

        public static Filtros ninguno() {
            return new Filtros(
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty());
        }

        /** Los mismos filtros con la categoria ya resuelta a su id. */
        public Filtros conCategoria(Optional<UUID> id) {
            return new Filtros(patron, id, socioId, precioMin, precioMax, entregaMaxDias, calificacionMin);
        }

        /** Escapa los comodines de LIKE: buscar «50%» busca el texto, no «50 y cualquier cosa». */
        public static String escaparComodines(String texto) {
            return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        }
    }

    public record Publicacion(
            UUID id,
            UUID socioId,
            String nombreDelSocio,
            String logoDelSocio,
            String titulo,
            String texto,
            String imagenUrl,
            BigDecimal precio,
            String moneda,
            int entregaEstimadaDias,
            OffsetDateTime vigenteDesde,
            OffsetDateTime vigenteHasta,
            String categoriaCodigo,
            String categoriaNombre,
            CalificacionAgregada calificacion,
            BigDecimal promedioOrden) {}
}
