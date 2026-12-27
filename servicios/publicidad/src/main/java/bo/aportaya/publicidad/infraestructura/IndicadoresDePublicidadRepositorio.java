package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.dominio.Periodo;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · lo que {@code publicidad} cuenta de la tienda y de sus anuncios. El dia es el de La Paz. Los importes son el costo
 * registrado de vistas y toques: un registro auxiliar de publicidad, no el mayor.
 */
@Repository
public class IndicadoresDePublicidadRepositorio {

    /** Una venta confirmada: entregada, sin pago deshecho (la misma regla que «Ventas confirmadas» del perfil). */
    private static final String VENTA =
            """
            c.estado IN ('ENTREGA_CONFIRMADA', 'PAGADA') AND c.pago_revertido_en IS NULL
            AND (c.entregada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    /** Ventas confirmadas y comercios distintos que tuvieron al menos una. */
    public record Ventas(long compras, long comercios) {}

    /** Lo gastado en una moneda y cuantos cargos lo forman. */
    public record Consumido(BigDecimal total, long cargos) {}

    public Ventas ventas(DSLContext dsl, Periodo p) {
        Record r = dsl.fetchSingle(
                """
                SELECT count(*), count(DISTINCT c.socio_comercial_id) FROM publicidad.compra_a_aliado c WHERE %s"""
                        .formatted(VENTA),
                p.inicio(),
                p.fin());
        return new Ventas(r.get(0, Long.class), r.get(1, Long.class));
    }

    public PersonasDetras compradores(DSLContext dsl, Periodo p) {
        return PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                SELECT c.comprada_por FROM publicidad.compra_a_aliado c WHERE %s"""
                                .formatted(VENTA),
                        p.inicio(),
                        p.fin()));
    }

    private static final String VISTAS =
            """
            SELECT count(*) FROM publicidad.impresion_anuncio
             WHERE (mostrada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    private static final String TOQUES =
            """
            SELECT count(*) FROM publicidad.clic_anuncio
             WHERE (clic_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    private static final String CONVERSIONES =
            """
            SELECT count(*) FROM publicidad.conversion_anuncio
             WHERE (ocurrida_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    /** Aperturas por clic de enlaces y paginas (CU-187), sin robots. Son aperturas, no personas. */
    private static final String CLICS_EN_ENLACES =
            """
            SELECT COALESCE(SUM(total), 0) FROM publicidad.apertura_diaria
             WHERE tipo = 'CLIC' AND NOT robot AND dia BETWEEN ? AND ?
            """;

    public long clicsEnEnlaces(DSLContext dsl, Periodo p) {
        return contar(dsl, CLICS_EN_ENLACES, p);
    }

    public long vistas(DSLContext dsl, Periodo p) {
        return contar(dsl, VISTAS, p);
    }

    public long toques(DSLContext dsl, Periodo p) {
        return contar(dsl, TOQUES, p);
    }

    public long conversiones(DSLContext dsl, Periodo p) {
        return contar(dsl, CONVERSIONES, p);
    }

    /** Si alguna vez se registro una conversion: hoy nada las escribe. */
    public boolean hayRegistroDeConversiones(DSLContext dsl) {
        return dsl.fetchSingle("SELECT EXISTS (SELECT 1 FROM publicidad.conversion_anuncio)")
                .get(0, Boolean.class);
    }

    /** Quienes tocaron entre quienes vieron, y quienes vieron. */
    public PersonasDetras delaTasa(DSLContext dsl, Periodo p) {
        String vieron =
                """
                SELECT i.usuario_id FROM publicidad.impresion_anuncio i
                 WHERE (i.mostrada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                """;
        var quienesVieron = PersonasDetras.contar(dsl, DSL.resultQuery(vieron, p.inicio(), p.fin()));
        var quienesTocaron = PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                SELECT cl.usuario_id FROM publicidad.clic_anuncio cl WHERE (cl.clic_en AT TIME ZONE
                'America/La_Paz')::date BETWEEN ? AND ? AND cl.usuario_id IN (%s)"""
                                .formatted(vieron),
                        p.inicio(),
                        p.fin(),
                        p.inicio(),
                        p.fin()));
        return PersonasDetras.deTasa(quienesTocaron, quienesVieron);
    }

    /**
     * La suma del costo de vistas y toques del periodo en esa moneda, redondeada UNA vez a centavos (mitad hacia arriba, como las
     * lineas de la factura).
     */
    public Consumido consumido(DSLContext dsl, Periodo p, String moneda) {
        Record r = dsl.fetchSingle(
                """
                SELECT COALESCE(round(SUM(x.costo), 2), 0), count(*) FROM (%s) x"""
                        .formatted(CARGOS),
                p.inicio(),
                p.fin(),
                moneda,
                p.inicio(),
                p.fin(),
                moneda);
        return new Consumido(r.get(0, BigDecimal.class), r.get(1, Long.class));
    }

    /** Los anunciantes detras de ese gasto, con lo que puso cada uno. */
    public PersonasDetras anunciantes(DSLContext dsl, Periodo p, String moneda) {
        return PersonasDetras.deImportes(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT cta.anunciante_id, x.costo
                          FROM (%s) x
                          JOIN publicidad.anuncio a ON a.id = x.anuncio_id
                          JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                          JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
                          JOIN publicidad.cuenta_publicitaria cta ON cta.id = c.cuenta_publicitaria_id
                        """
                                .formatted(CARGOS),
                        p.inicio(),
                        p.fin(),
                        moneda,
                        p.inicio(),
                        p.fin(),
                        moneda));
    }

    private static final String CARGOS =
            """
            SELECT i.anuncio_id, i.costo FROM publicidad.impresion_anuncio i
             WHERE i.costo > 0 AND (i.mostrada_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ? AND i.moneda = ?
            UNION ALL
            SELECT i.anuncio_id, cl.costo FROM publicidad.clic_anuncio cl
              JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
             WHERE cl.costo > 0 AND (cl.clic_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ? AND cl.moneda = ?
            """;

    private static long contar(DSLContext dsl, String consulta, Periodo p) {
        return dsl.fetchSingle(consulta, p.inicio(), p.fin()).get(0, Long.class);
    }
}
