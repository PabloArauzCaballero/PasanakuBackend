package bo.aportaya.publicidad.infraestructura;

import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.A_LA_VENTA;
import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.BUSQUEDA;
import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.CERCANAS;
import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.CON_CERCANIA;
import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.PUBLICACIONES;
import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.SIN_SUCURSAL;
import static bo.aportaya.publicidad.infraestructura.SqlDelCatalogo.UNIR_CERCANIA;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.dominio.CursorDelCatalogo;
import bo.aportaya.publicidad.dominio.ImagenDeLaTienda;
import bo.aportaya.publicidad.dominio.OrdenDelCatalogo;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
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
        var parametros = new ArrayList<Object>();
        var sql = new StringBuilder();
        filtros.cercania().ifPresent(c -> {
            Integer km = c.radioKm().orElse(null);
            sql.append(CERCANAS);
            parametros.addAll(Arrays.asList(c.latitud(), c.longitud(), km, c.latitud(), km, c.latitud(), km));
        });
        sql.append("SELECT * FROM (SELECT v.*");
        sql.append(filtros.cercania().isPresent() ? CON_CERCANIA : "");
        sql.append(" FROM (").append(A_LA_VENTA);
        parametros.add(ahora);
        parametros.add(ahora);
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
        sql.append("\n) v");
        sql.append(filtros.cercania().isPresent() ? UNIR_CERCANIA : "");
        sql.append(") t WHERE TRUE");
        filtros.cercania().flatMap(Cercania::radioKm).ifPresent(km -> {
            sql.append(" AND t.metros_orden <= ?");
            parametros.add(km * 1000);
        });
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

    /** Esas publicaciones, esten o no a la venta (CU-162), con su pieza APROBADA. */
    public List<Encontrada> porIds(DSLContext dsl, List<UUID> ids, OffsetDateTime ahora) {
        if (ids.isEmpty()) {
            return List.of();
        }
        UUID[] pedidas = ids.toArray(UUID[]::new);
        var vigentes = new HashSet<>(dsl.fetch(A_LA_VENTA + " AND p.id = ANY (?::uuid[])", ahora, ahora, pedidas)
                .map(f -> f.get("id", UUID.class)));
        return dsl
                .fetch(PUBLICACIONES + " WHERE p.id = ANY (?::uuid[])", (Object) pedidas)
                .map(CatalogoDeAliadosRepositorio::publicacion)
                .stream()
                .map(p -> new Encontrada(p, vigentes.contains(p.id())))
                .toList();
    }

    /** Lista blanca → SQL fijo. La entrada de la persona nunca llega aca como texto. */
    private static String ordenarPor(OrdenDelCatalogo orden) {
        return switch (orden) {
            case RECIENTES -> "t.vigente_desde DESC, t.id DESC";
            case PRECIO_ASC -> "t.precio ASC, t.id ASC";
            case PRECIO_DESC -> "t.precio DESC, t.id DESC";
            case MEJOR_CALIFICADOS -> "t.promedio_orden DESC, t.cantidad DESC, t.id DESC";
            case CERCANIA -> "t.metros_orden ASC, t.id ASC";
        };
    }

    /** La fila siguiente a la del cursor, con la misma direccion que {@link #ordenarPor}. */
    private static String despuesDe(OrdenDelCatalogo orden) {
        return switch (orden) {
            case RECIENTES -> "(t.vigente_desde, t.id) < (?::timestamptz, ?::uuid)";
            case PRECIO_ASC -> "(t.precio, t.id) > (?::numeric, ?::uuid)";
            case PRECIO_DESC -> "(t.precio, t.id) < (?::numeric, ?::uuid)";
            case MEJOR_CALIFICADOS -> "(t.promedio_orden, t.cantidad, t.id) < (?::numeric, ?::bigint, ?::uuid)";
            case CERCANIA -> "(t.metros_orden, t.id) > (?::integer, ?::uuid)";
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
                ImagenDeLaTienda.url(f.get("pieza_id", UUID.class), f.get("recurso", String.class)),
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
                f.get("promedio_orden", BigDecimal.class),
                f.field("metros_orden") == null ? SIN_SUCURSAL : f.get("metros_orden", Integer.class),
                f.field("sucursal_id") == null || f.get("sucursal_id") == null
                        ? Optional.empty()
                        : Optional.of(new SucursalCercana(
                                f.get("sucursal_id", UUID.class),
                                f.get("sucursal_nombre", String.class),
                                f.get("sucursal_ciudad", String.class),
                                f.get("metros_orden", Integer.class))));
    }

    /** Desde donde se mira (posicion aproximada) y hasta que distancia. */
    public record Cercania(BigDecimal latitud, BigDecimal longitud, Optional<Integer> radioKm) {}

    public record SucursalCercana(UUID id, String nombre, String ciudad, int metros) {}

    public record Encontrada(Publicacion publicacion, boolean aLaVenta) {}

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
            Optional<Integer> calificacionMin,
            Optional<Cercania> cercania) {

        public static Filtros ninguno() {
            return new Filtros(
                    Optional.empty(),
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
            return new Filtros(patron, id, socioId, precioMin, precioMax, entregaMaxDias, calificacionMin, cercania);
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
            BigDecimal promedioOrden,
            int metrosOrden,
            Optional<SucursalCercana> cercana) {}
}
