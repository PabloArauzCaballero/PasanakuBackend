package bo.aportaya.publicidad.infraestructura;

/** Las sentencias fijas de {@link CatalogoDeAliadosRepositorio}: nada de lo que manda la persona se arma aca como texto. */
final class SqlDelCatalogo {

    private SqlDelCatalogo() {}

    static final String PUBLICACIONES =
            """
            SELECT p.id, p.socio_comercial_id, s.razon_social, s.logo_url, c.titulo, c.texto, c.id AS pieza_id,
                   CASE WHEN c.tipo_recurso = 'IMAGEN' THEN c.url_recurso END AS recurso,
                   p.precio, p.moneda, p.entrega_estimada_dias, p.vigente_desde, p.vigente_hasta,
                   cat.codigo AS categoria_codigo, cat.nombre AS categoria_nombre,
                   r.uno, r.dos, r.tres, r.cuatro, r.cinco, r.cantidad,
                   CASE WHEN r.cantidad > 0 THEN round(r.suma::numeric / r.cantidad, 1) ELSE -1 END AS promedio_orden
              FROM publicidad.publicacion_comercial p
              JOIN publicidad.socio_comercial s ON s.id = p.socio_comercial_id
              JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
              JOIN publicidad.anunciante a ON a.id = c.anunciante_id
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
                      AND rc.estado_moderacion = 'PUBLICADA') r""";

    static final String A_LA_VENTA = PUBLICACIONES
            + """

             WHERE p.estado = 'PUBLICADA' AND s.estado = 'ACTIVO' AND a.estado = 'ACTIVO'
               AND publicidad.socio_verificado(s.id)
               AND a.socio_comercial_id = p.socio_comercial_id
               AND p.vigente_desde <= ?::timestamptz
               AND (p.vigente_hasta IS NULL OR p.vigente_hasta > ?::timestamptz)""";

    /**
     * CU-140 (E3) · la sucursal ACTIVA mas cercana de cada negocio, una sola vez por negocio y no por publicacion. Con
     * radio, una franja de grados descarta lo lejano por el indice de ubicacion antes de calcular distancias; la franja
     * mira solo la latitud (111 km por grado, con holgura) y despues manda la distancia. El desempate por id hace que la sucursal elegida sea siempre la misma.
     */
    static final String CERCANAS =
            """
            WITH cercana AS (
                SELECT DISTINCT ON (u.socio_comercial_id) u.socio_comercial_id AS cercana_socio, u.id AS sucursal_id,
                       u.nombre AS sucursal_nombre, u.ciudad AS sucursal_ciudad, u.metros
                  FROM (SELECT su.*, publicidad.distancia_metros(su.latitud, su.longitud, ?::numeric, ?::numeric) AS metros
                          FROM publicidad.sucursal_socio su
                         WHERE su.estado = 'ACTIVA'
                           AND (?::integer IS NULL
                                OR (su.latitud BETWEEN ?::numeric - ?::numeric / 111.0 - 0.01
                                                   AND ?::numeric + ?::numeric / 111.0 + 0.01))) u
                 ORDER BY u.socio_comercial_id, u.metros, u.id)
            """;

    /** Sin sucursal va al final de CERCANIA, sin perder el orden estable. */
    static final int SIN_SUCURSAL = Integer.MAX_VALUE;

    /** R-PUB-09 · la expresion de cada indice, tal cual; el patron ya viene escapado ({@code %}, {@code _}). */
    static final String BUSQUEDA =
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

    static final String CON_CERCANIA =
            ", ce.sucursal_id, ce.sucursal_nombre, ce.sucursal_ciudad, coalesce(ce.metros, 2147483647) AS metros_orden";
    static final String UNIR_CERCANIA = " LEFT JOIN cercana ce ON ce.cercana_socio = v.socio_comercial_id";
}
