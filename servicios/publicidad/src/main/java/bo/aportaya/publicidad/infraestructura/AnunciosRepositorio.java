package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.Desempeno;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import bo.aportaya.publicidad.dominio.anuncios.Anuncio;
import bo.aportaya.publicidad.dominio.anuncios.AnuncioMostrado;
import bo.aportaya.publicidad.dominio.anuncios.ImagenSubida;
import bo.aportaya.publicidad.dominio.anuncios.LugarConCupo;
import bo.aportaya.publicidad.dominio.anuncios.PublicoElegible;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-183 · el anuncio visto entero: campana, conjunto, pieza, lugar, publico y lo que se midio. */
@Component
public class AnunciosRepositorio {

    /**
     * Cuantos anuncios se turnan hoy en el espacio {@code e}, en el instante y el mes de {@code k}: los mismos que cuenta
     * la entrega ({@link CandidatosRepositorio}). Quien no puede pagar otra vista en el mes no ocupa lugar.
     */
    private static final String OCUPADOS =
            """
            SELECT count(*)::int FROM publicidad.anuncio o
              JOIN publicidad.conjunto_anuncios oj ON oj.id = o.conjunto_anuncios_id
              JOIN publicidad.campana_publicitaria oc ON oc.id = oj.campana_publicitaria_id
              JOIN publicidad.cuenta_publicitaria ocu ON ocu.id = oc.cuenta_publicitaria_id AND ocu.moneda = oj.moneda
              JOIN publicidad.pieza_creativa op ON op.id = o.pieza_creativa_id
             WHERE oj.espacio_publicitario_id = e.id AND o.estado = 'EN_ENTREGA'
               AND oj.estado IN ('ACTIVO', 'AGOTADO') AND oc.estado = 'ACTIVA' AND ocu.estado = 'ACTIVA'
               AND op.estado_moderacion = 'APROBADA'
               AND oc.fecha_inicio <= k.ahora AND (oc.fecha_fin IS NULL OR oc.fecha_fin > k.ahora)
               AND (ocu.limite_gasto_mensual IS NULL
                    OR ocu.limite_gasto_mensual
                         - CASE WHEN ocu.mes_consumido = k.mes THEN ocu.saldo_consumido_mes ELSE 0 END
                         >= CASE WHEN oj.modelo_puja = 'CPC' THEN oj.puja_maxima ELSE ROUND(oj.puja_maxima / 1000, 4) END)
            """;

    /** El primer espacio activo de un tipo, con su cupo. */
    private static final String LUGAR =
            """
            SELECT e.id, e.capacidad_maxima_simultanea AS capacidad, (
            """
                    + OCUPADOS
                    + """
                   ) AS ocupados
              FROM publicidad.espacio_publicitario e
              CROSS JOIN (SELECT ?::timestamptz AS ahora, ?::text AS mes) k
             WHERE e.tipo = ? AND e.activo
             ORDER BY e.codigo LIMIT 1
            """;

    /** Solo un socio comercial tiene pagina en la tienda, que es a donde lleva el toque: los demas no admiten toques. */
    private static final String VISTA =
            """
            SELECT c.id, cu.id AS cuenta_id, (c.creada_por IS NULL) AS sin_autor, c.nombre, an.razon_social_facturacion AS anunciante, c.estado,
                   (c.estado = 'PAUSADA' AND COALESCE(c.pausada_por <> an.usuario_dueno_id, true)) AS pausado_por_la_plataforma,
                   c.fecha_inicio, c.fecha_fin,
                   c.presupuesto_total, c.moneda, cj.presupuesto_diario, cj.modelo_puja, cj.puja_maxima,
                   cj.tope_por_persona_dia, e.tipo AS tipo_de_espacio, s.nombre AS publico,
                   s.criterios->>'publico' AS codigo_de_publico,
                   p.id AS pieza_id, p.titulo, p.texto, (an.socio_comercial_id IS NOT NULL) AS admite_toques,
                   v.vistas, v.personas, v.gastado_en_vistas, t.toques, t.gastado_en_toques,
                   CASE WHEN c.estado <> 'ACTIVA' THEN NULL
                        WHEN c.fecha_fin <= k.ahora THEN 'TERMINO'
                        WHEN c.fecha_inicio > k.ahora THEN 'EMPIEZA_DESPUES'
                        WHEN cu.limite_gasto_mensual
                               - CASE WHEN cu.mes_consumido = k.mes THEN cu.saldo_consumido_mes ELSE 0 END
                               < CASE WHEN cj.modelo_puja = 'CPC' THEN cj.puja_maxima ELSE ROUND(cj.puja_maxima / 1000, 4) END
                             THEN 'LIMITE_DEL_MES'
                        WHEN a.estado = 'PROGRAMADO' AND e.capacidad_maxima_simultanea <= (
            """
                    + OCUPADOS
                    + """
                             )
                             THEN 'SIN_LUGAR'
                   END AS no_sale_por
              FROM publicidad.campana_publicitaria c
              CROSS JOIN (SELECT ?::timestamptz AS ahora, ?::text AS mes) k
              JOIN publicidad.cuenta_publicitaria cu ON cu.id = c.cuenta_publicitaria_id
              JOIN publicidad.anunciante an ON an.id = cu.anunciante_id
              JOIN LATERAL (SELECT * FROM publicidad.conjunto_anuncios
                             WHERE campana_publicitaria_id = c.id ORDER BY id LIMIT 1) cj ON true
              JOIN publicidad.espacio_publicitario e ON e.id = cj.espacio_publicitario_id
              JOIN publicidad.segmento_audiencia s ON s.id = cj.segmento_audiencia_id
              JOIN LATERAL (SELECT * FROM publicidad.anuncio
                             WHERE conjunto_anuncios_id = cj.id ORDER BY id LIMIT 1) a ON true
              JOIN publicidad.pieza_creativa p ON p.id = a.pieza_creativa_id
              CROSS JOIN LATERAL (
                   SELECT count(*) AS vistas, count(DISTINCT i.usuario_id) AS personas,
                          COALESCE(SUM(i.costo), 0) AS gastado_en_vistas
                     FROM publicidad.impresion_anuncio i
                     JOIN publicidad.anuncio x ON x.id = i.anuncio_id
                     JOIN publicidad.conjunto_anuncios y ON y.id = x.conjunto_anuncios_id
                    WHERE y.campana_publicitaria_id = c.id) v
              CROSS JOIN LATERAL (
                   SELECT count(*) AS toques, COALESCE(SUM(cl.costo), 0) AS gastado_en_toques
                     FROM publicidad.clic_anuncio cl
                     JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
                     JOIN publicidad.anuncio x ON x.id = i.anuncio_id
                     JOIN publicidad.conjunto_anuncios y ON y.id = x.conjunto_anuncios_id
                    WHERE y.campana_publicitaria_id = c.id) t
             WHERE e.tipo IN ('BANNER_INICIO', 'LISTADO_GRUPOS_DESTACADO')
               AND (?::uuid IS NULL OR c.id = ?::uuid)
               AND (?::timestamptz IS NULL OR (c.fecha_inicio, c.id) < (?::timestamptz, ?::uuid))
             ORDER BY c.fecha_inicio DESC, c.id DESC
             LIMIT ?
            """;

    public Optional<Anuncio> uno(DSLContext dsl, UUID campanaId, OffsetDateTime ahora) {
        return dsl.fetchOptional(VISTA, ahora, mesDe(ahora), campanaId, campanaId, null, null, null, 1)
                .map(AnunciosRepositorio::anuncio);
    }

    /** El mes de La Paz, como lo guarda la cuenta. */
    private static String mesDe(OffsetDateTime ahora) {
        return YearMonth.from(ahora.atZoneSameInstant(Reloj.ZONA)).toString();
    }

    public List<Anuncio> pagina(
            DSLContext dsl, OffsetDateTime antesDe, UUID antesDeId, int limite, OffsetDateTime ahora) {
        return dsl.fetch(VISTA, ahora, mesDe(ahora), null, null, antesDe, antesDe, antesDeId, limite)
                .map(AnunciosRepositorio::anuncio);
    }

    private static Anuncio anuncio(Record f) {
        return new Anuncio(
                f.get("id", UUID.class),
                f.get("cuenta_id", UUID.class),
                f.get("sin_autor", Boolean.class),
                f.get("nombre", String.class),
                f.get("anunciante", String.class),
                f.get("estado", String.class),
                f.get("pausado_por_la_plataforma", Boolean.class),
                Optional.ofNullable(f.get("no_sale_por", String.class)),
                f.get("fecha_inicio", OffsetDateTime.class),
                Optional.ofNullable(f.get("fecha_fin", OffsetDateTime.class)),
                f.get("presupuesto_total", BigDecimal.class),
                f.get("presupuesto_diario", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("modelo_puja", String.class),
                f.get("puja_maxima", BigDecimal.class),
                Optional.ofNullable(f.get("tope_por_persona_dia", Integer.class)),
                LugarDeAnuncio.delTipo(f.get("tipo_de_espacio", String.class)).orElseThrow(),
                f.get("publico", String.class),
                PublicoDeAnuncio.de(f.get("codigo_de_publico", String.class)),
                f.get("pieza_id", UUID.class),
                f.get("titulo", String.class),
                Optional.ofNullable(f.get("texto", String.class)),
                new Desempeno(
                        f.get("vistas", Long.class),
                        f.get("personas", Long.class),
                        f.get("admite_toques", Boolean.class),
                        f.get("toques", Long.class),
                        f.get("gastado_en_vistas", BigDecimal.class)
                                .add(f.get("gastado_en_toques", BigDecimal.class))));
    }

    /** El espacio activo de un lugar y cuantos anuncios vivos se turnan en el. */
    public Optional<LugarConCupo> lugar(DSLContext dsl, LugarDeAnuncio lugar, OffsetDateTime ahora) {
        return dsl.fetchOptional(LUGAR, ahora, mesDe(ahora), lugar.tipoDeEspacio())
                .map(f -> new LugarConCupo(
                        lugar,
                        f.get("id", UUID.class),
                        f.get("capacidad", Integer.class),
                        f.get("ocupados", Integer.class)));
    }

    /**
     * Cuantas personas de cada publico vieron algun anuncio desde esa fecha. Por telefono no hay cuenta: la vista no guarda
     * de que sistema era.
     */
    public Map<PublicoDeAnuncio, Integer> personasPorPublico(DSLContext dsl, OffsetDateTime desde) {
        var f = dsl.fetchOne(
                """
                SELECT count(*)::int AS todas, count(*) FILTER (WHERE compro)::int AS compraron
                  FROM (SELECT v.usuario_id, EXISTS (SELECT 1 FROM publicidad.compra_a_aliado c
                                                      WHERE c.comprada_por = v.usuario_id
                                                        AND c.estado IN ('ENTREGA_CONFIRMADA', 'PAGADA')) AS compro
                          FROM (SELECT DISTINCT usuario_id FROM publicidad.impresion_anuncio
                                 WHERE mostrada_en >= ?::timestamptz AND usuario_id IS NOT NULL) v) p
                """,
                desde);
        int todas = f.get("todas", Integer.class);
        int compraron = f.get("compraron", Integer.class);
        return Map.of(
                PublicoDeAnuncio.TODAS, todas,
                PublicoDeAnuncio.COMPRO_EN_LA_TIENDA, compraron,
                PublicoDeAnuncio.SIN_COMPRAS, todas - compraron);
    }

    /** Los publicos sembrados que el servicio sabe comprobar, con el nombre que lee la persona. */
    public List<PublicoElegible> publicos(DSLContext dsl) {
        return dsl
                .fetch(
                        """
                        SELECT DISTINCT ON (criterios->>'publico') id, nombre, criterios->>'publico' AS publico
                          FROM publicidad.segmento_audiencia
                         WHERE reutilizable AND criterios->>'publico' IS NOT NULL
                         ORDER BY criterios->>'publico', creado_en, id
                        """)
                .stream()
                .flatMap(f -> PublicoDeAnuncio.de(f.get("publico", String.class)).stream()
                        .map(p -> new PublicoElegible(p, f.get("id", UUID.class), f.get("nombre", String.class))))
                .sorted(Comparator.comparing(PublicoElegible::publico))
                .toList();
    }

    public List<ImagenSubida> imagenes(DSLContext dsl, UUID anuncianteId, UUID piezaId, int limite) {
        return dsl.fetch(
                        """
                        SELECT p.id, p.titulo, p.texto, p.estado_moderacion, p.creada_en, r.motivo
                          FROM publicidad.pieza_creativa p
                          LEFT JOIN LATERAL (SELECT motivo FROM publicidad.revision_creativa
                                              WHERE pieza_creativa_id = p.id ORDER BY id LIMIT 1) r ON true
                         WHERE p.anunciante_id = ? AND (?::uuid IS NULL OR p.id = ?::uuid)
                           AND starts_with(p.url_recurso, 'publicidad/anuncios/')
                         ORDER BY p.creada_en DESC, p.id DESC LIMIT ?
                        """,
                        anuncianteId,
                        piezaId,
                        piezaId,
                        limite)
                .map(f -> new ImagenSubida(
                        f.get("id", UUID.class),
                        f.get("titulo", String.class),
                        Optional.ofNullable(f.get("texto", String.class)),
                        f.get("estado_moderacion", String.class),
                        Optional.ofNullable(f.get("motivo", String.class)),
                        f.get("creada_en", OffsetDateTime.class)));
    }

    /** La clave del objeto en el almacen, no una URL. */
    public Optional<String> recursoDeLaPieza(DSLContext dsl, UUID piezaId) {
        return dsl.fetchOptional("SELECT url_recurso FROM publicidad.pieza_creativa WHERE id = ?", piezaId)
                .map(f -> f.get("url_recurso", String.class));
    }

    /** Lo que se le muestra a la persona, solo si la vista es suya. */
    public Optional<AnuncioMostrado> mostrado(DSLContext dsl, UUID impresionId, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT i.id, p.titulo, p.texto, p.url_recurso, an.socio_comercial_id, so.razon_social
                          FROM publicidad.impresion_anuncio i
                          JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                          JOIN publicidad.pieza_creativa p ON p.id = a.pieza_creativa_id
                          JOIN publicidad.anunciante an ON an.id = p.anunciante_id
                          LEFT JOIN publicidad.socio_comercial so ON so.id = an.socio_comercial_id
                         WHERE i.id = ? AND i.usuario_id = ?
                        """,
                        impresionId,
                        usuarioId)
                .map(f -> new AnuncioMostrado(
                        f.get("id", UUID.class),
                        f.get("titulo", String.class),
                        Optional.ofNullable(f.get("texto", String.class)),
                        f.get("url_recurso", String.class),
                        Optional.ofNullable(f.get("socio_comercial_id", UUID.class)),
                        Optional.ofNullable(f.get("razon_social", String.class))));
    }
}
