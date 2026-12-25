package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-140 · el perfil publico de un socio y sus estadisticas, todo con datos propios de publicidad (regla 98.1.1).
 *
 * <p>Respuesta minima (regla 90.1.8): se leen nombre, logo y descripcion; nunca {@code numero_documento},
 * {@code email_contacto}, {@code telefono_contacto}, representantes ni compradores. Las estadisticas son conteos y
 * promedios: ningun identificador de quien compro sale de aca.
 */
@Component
public class PerfilDeSocioRepositorio {

    /** Cuantas publicaciones del socio estan a la venta ahora: las mismas condiciones que el catalogo. */
    private static final String A_LA_VENTA_DEL_SOCIO =
            """
            SELECT count(*) AS n
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.pieza_creativa c
                ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
              JOIN publicidad.anunciante a
                ON a.id = c.anunciante_id AND a.estado = 'ACTIVO' AND a.socio_comercial_id = p.socio_comercial_id
             WHERE p.socio_comercial_id = ?::uuid
               AND p.estado = 'PUBLICADA'
               AND p.vigente_desde <= ?::timestamptz
               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)""";

    /** La categoria con mas publicaciones a la venta; desempata el orden del carrusel y el codigo. */
    private static final String CATEGORIA_PRINCIPAL =
            """
            SELECT cat.codigo, cat.nombre
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.pieza_creativa c
                ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
              JOIN publicidad.anunciante a
                ON a.id = c.anunciante_id AND a.estado = 'ACTIVO' AND a.socio_comercial_id = p.socio_comercial_id
              JOIN publicidad.categoria_comercial cat ON cat.id = p.categoria_id
             WHERE p.socio_comercial_id = ?::uuid
               AND p.estado = 'PUBLICADA'
               AND p.vigente_desde <= ?::timestamptz
               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)
             GROUP BY cat.codigo, cat.nombre, cat.orden
             ORDER BY count(*) DESC, cat.orden, cat.codigo
             LIMIT 1""";

    /** El socio, solo si esta ACTIVO: inexistente y no ACTIVO dan lo mismo (404 igual, sin contar por que). */
    public Optional<Socio> activo(DSLContext dsl, UUID socioId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT id, razon_social, logo_url, descripcion
                          FROM publicidad.socio_comercial
                         WHERE id = ?::uuid AND estado = 'ACTIVO' AND publicidad.socio_verificado(id)""",
                        socioId))
                .map(f -> new Socio(
                        f.get("id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("logo_url", String.class),
                        f.get("descripcion", String.class)));
    }

    /** Estrellas AL SOCIO de las resenas PUBLICADAS (las en revision u ocultas no cuentan). */
    public CalificacionAgregada calificacion(DSLContext dsl, UUID socioId) {
        var f = dsl.fetchOne(
                """
                SELECT count(*) FILTER (WHERE estrellas_socio = 1) AS uno,
                       count(*) FILTER (WHERE estrellas_socio = 2) AS dos,
                       count(*) FILTER (WHERE estrellas_socio = 3) AS tres,
                       count(*) FILTER (WHERE estrellas_socio = 4) AS cuatro,
                       count(*) FILTER (WHERE estrellas_socio = 5) AS cinco
                  FROM publicidad.resena_compra
                 WHERE socio_comercial_id = ?::uuid AND estado_moderacion = 'PUBLICADA'""",
                socioId);
        return new CalificacionAgregada(
                f.get("uno", Long.class),
                f.get("dos", Long.class),
                f.get("tres", Long.class),
                f.get("cuatro", Long.class),
                f.get("cinco", Long.class));
    }

    /**
     * Ventas confirmadas (compras ENTREGA_CONFIRMADA o PAGADA) y, de esas, cuantas tienen su operacion de ENTREGA y
     * cuantos segundos sumaron entre la compra y la primera ENTREGA.
     *
     * <p>{@code compra_a_aliado} tiene seguridad por fila de titular: el organismo llama a esto con el rol de sistema
     * ({@code Datos.comoSistema}) porque son conteos de TODAS las compras del socio, no las de quien mira. Por eso
     * esta consulta devuelve solo numeros.
     */
    public Ventas ventas(DSLContext dsl, UUID socioId) {
        var f = dsl.fetchOne(
                """
                SELECT count(*) AS confirmadas,
                       count(e.entregada_en) AS con_entrega,
                       coalesce(sum(extract(epoch FROM (e.entregada_en - c.creada_en))), 0) AS segundos
                  FROM publicidad.compra_a_aliado c
                  LEFT JOIN LATERAL (
                        SELECT min(o.creada_en) AS entregada_en
                          FROM publicidad.compra_a_aliado_operacion o
                         WHERE o.compra_a_aliado_id = c.id AND o.tipo = 'ENTREGA') e ON TRUE
                 WHERE c.socio_comercial_id = ?::uuid
                   AND c.estado IN ('ENTREGA_CONFIRMADA', 'PAGADA')""",
                socioId);
        return new Ventas(
                f.get("confirmadas", Long.class),
                f.get("con_entrega", Long.class),
                f.get("segundos", BigDecimal.class));
    }

    /**
     * Cuantas publicaciones del socio estan a la venta ahora (mismas condiciones que el catalogo) y la categoria con
     * mas de ellas (desempate por el orden del carrusel y el codigo); vacia si ninguna tiene categoria.
     */
    public Vidriera vidriera(DSLContext dsl, UUID socioId, OffsetDateTime ahora) {
        long activas = dsl.fetchOne(A_LA_VENTA_DEL_SOCIO, socioId, ahora, ahora).get("n", Long.class);
        var principal = Optional.ofNullable(dsl.fetchOne(CATEGORIA_PRINCIPAL, socioId, ahora, ahora))
                .map(f -> new CategoriaPrincipal(f.get("codigo", String.class), f.get("nombre", String.class)));
        return new Vidriera(activas, principal);
    }

    public record Socio(UUID id, String nombre, String logoUrl, String descripcion) {}

    public record Ventas(long confirmadas, long conEntrega, BigDecimal segundosHastaLaEntrega) {

        /** Dias promedio hasta la entrega con un decimal (HALF_UP sobre la suma exacta); vacio sin entregas. */
        public Optional<String> promedioDeDias() {
            if (conEntrega == 0) {
                return Optional.empty();
            }
            return Optional.of(segundosHastaLaEntrega
                    .divide(BigDecimal.valueOf(conEntrega * 86_400L), 1, RoundingMode.HALF_UP)
                    .toPlainString());
        }
    }

    public record CategoriaPrincipal(String codigo, String nombre) {}

    public record Vidriera(long publicacionesActivas, Optional<CategoriaPrincipal> categoriaPrincipal) {}
}
