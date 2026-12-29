package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.ConsumoSinFacturar.Facturado;
import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import bo.aportaya.publicidad.dominio.LineasDeFactura.Linea;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code factura_publicidad}, el consumo que la origina y lo que ya se cobro. */
@Component
public class FacturacionRepositorio {

    private static final String ESQUEMA = "publicidad";

    /**
     * Lo consumido por cuenta, campana y mes, hasta {@code hasta} inclusive; {@code cuentaId} vacia, todas las cuentas. Es la
     * unica consulta del consumo: el total de la factura sale de sumar estas filas, asi una impresion que entra en el medio no
     * hace que las lineas y el total miren cosas distintas.
     *
     * <p>El mes es el de la zona del negocio ({@link Reloj#ZONA}), escrita en la consulta: sin ella lo decidia la zona de la
     * SESION, que el driver fija con la de la JVM, y un clic del 30 de septiembre a las 21:00 en La Paz se facturaba en octubre.
     *
     * <p>Un costo en una moneda distinta a la de la cuenta se avisa ({@link Consumo#enOtraMoneda}): nunca se suma.
     */
    public List<Consumo> consumos(DSLContext dsl, UUID cuentaId, YearMonth hasta) {
        OffsetDateTime fin =
                hasta.plusMonths(1).atDay(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        return dsl.resultQuery(
                        """
                        SELECT cta.id AS cuenta_id, cta.moneda, an.razon_social_facturacion, c.id AS campana_id,
                               to_char(x.cuando AT TIME ZONE 'America/La_Paz', 'YYYY-MM') AS mes,
                               COALESCE(SUM(x.costo) FILTER (WHERE x.moneda = cta.moneda), 0) AS consumo,
                               bool_or(x.moneda <> cta.moneda) AS otra_moneda
                          FROM (SELECT i.anuncio_id, i.mostrada_en AS cuando, i.costo, i.moneda
                                  FROM publicidad.impresion_anuncio i
                                UNION ALL
                                SELECT i.anuncio_id, cl.clic_en, cl.costo, cl.moneda
                                  FROM publicidad.clic_anuncio cl
                                  JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id) x
                          JOIN publicidad.anuncio a ON a.id = x.anuncio_id
                          JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                          JOIN publicidad.campana_publicitaria c ON c.id = cj.campana_publicitaria_id
                          JOIN publicidad.cuenta_publicitaria cta ON cta.id = c.cuenta_publicitaria_id
                          JOIN publicidad.anunciante an ON an.id = cta.anunciante_id
                         WHERE x.costo > 0 AND x.cuando < ?::timestamptz AND (?::uuid IS NULL OR cta.id = ?::uuid)
                         GROUP BY cta.id, cta.moneda, an.razon_social_facturacion, c.id, mes
                        """,
                        fin,
                        cuentaId,
                        cuentaId)
                .fetch(f -> new Consumo(
                        f.get("cuenta_id", UUID.class),
                        f.get("razon_social_facturacion", String.class),
                        f.get("moneda", String.class),
                        new ConsumoDeCampana(
                                f.get("campana_id", UUID.class),
                                YearMonth.parse(f.get("mes", String.class)),
                                f.get("consumo", BigDecimal.class)),
                        f.get("otra_moneda", Boolean.class)));
    }

    /**
     * Lo ya cobrado, por cuenta y mes de consumo. Una factura de antes de las lineas aporta su total, sin campana. Una factura
     * con nota de credito aprobada Y confirmada por erp aporta cero: su consumo entra en la siguiente (R-PUB-51).
     */
    public List<Cobro> facturados(DSLContext dsl, UUID cuentaId) {
        return dsl.resultQuery(
                        """
                        SELECT f.cuenta_publicitaria_id AS cuenta_id, an.razon_social_facturacion, f.moneda,
                               f.periodo AS factura, COALESCE(l.periodo_consumo, f.periodo) AS mes,
                               l.campana_publicitaria_id AS campana_id,
                               CASE WHEN n.id IS NULL THEN COALESCE(l.consumo, f.monto_total) ELSE 0 END AS consumo,
                               CASE WHEN n.id IS NULL THEN COALESCE(l.monto, f.monto_total) ELSE 0 END AS monto
                          FROM publicidad.factura_publicidad f
                          LEFT JOIN publicidad.nota_credito_publicidad n
                                 ON n.factura_publicidad_id = f.id AND n.estado = 'APROBADA'
                                AND EXISTS (SELECT 1 FROM publicidad.cobro_de_factura_publicidad k
                                             WHERE k.factura_publicidad_id = f.id AND k.acreditada_en IS NOT NULL)
                          JOIN publicidad.cuenta_publicitaria cta ON cta.id = f.cuenta_publicitaria_id
                          JOIN publicidad.anunciante an ON an.id = cta.anunciante_id
                          LEFT JOIN publicidad.linea_factura_publicidad l ON l.factura_publicidad_id = f.id
                         WHERE (?::uuid IS NULL OR f.cuenta_publicitaria_id = ?::uuid)
                        """,
                        cuentaId,
                        cuentaId)
                .fetch(f -> new Cobro(
                        f.get("cuenta_id", UUID.class),
                        f.get("razon_social_facturacion", String.class),
                        f.get("moneda", String.class),
                        new Facturado(
                                YearMonth.parse(f.get("factura", String.class)),
                                YearMonth.parse(f.get("mes", String.class)),
                                f.get("campana_id", UUID.class),
                                f.get("consumo", BigDecimal.class),
                                f.get("monto", BigDecimal.class))));
    }

    public record Cobro(UUID cuentaId, String razonSocial, String moneda, Facturado facturado) {}

    public record Consumo(
            UUID cuentaId, String razonSocial, String moneda, ConsumoDeCampana deCampana, boolean enOtraMoneda) {}

    /**
     * Campanas cuyo gasto cargado al entregar no coincide con la suma de los costos guardados. Son dos escrituras distintas de
     * lo mismo, con los mismos decimales. Quien ya habia pasado su presupuesto quedo EN el tope al corregirse (R-PUB-03).
     */
    public List<UUID> campanasDescuadradas(DSLContext dsl) {
        return dsl.resultQuery(
                        """
                        SELECT c.id
                          FROM publicidad.campana_publicitaria c
                          LEFT JOIN (SELECT cj.campana_publicitaria_id, SUM(x.costo) AS costo
                                       FROM (SELECT i.anuncio_id, i.costo FROM publicidad.impresion_anuncio i
                                             UNION ALL
                                             SELECT i.anuncio_id, cl.costo FROM publicidad.clic_anuncio cl
                                               JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id) x
                                       JOIN publicidad.anuncio a ON a.id = x.anuncio_id
                                       JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                                      WHERE x.costo > 0
                                      GROUP BY cj.campana_publicitaria_id) g ON g.campana_publicitaria_id = c.id
                         WHERE c.presupuesto_consumido <> LEAST(c.presupuesto_total, COALESCE(g.costo, 0))
                         ORDER BY c.id
                        """)
                .fetch(f -> f.get("id", UUID.class));
    }

    /** Las lineas nacen con la factura, en su misma transaccion, y tampoco se modifican. */
    public void detallar(DSLContext dsl, UUID facturaId, String moneda, List<Linea> lineas) {
        for (Linea linea : lineas) {
            dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "linea_factura_publicidad")))
                    .set(DSL.field("id", UUID.class), UUID.randomUUID())
                    .set(DSL.field("factura_publicidad_id", UUID.class), facturaId)
                    .set(DSL.field("campana_publicitaria_id", UUID.class), linea.campanaId())
                    .set(
                            DSL.field("periodo_consumo", String.class),
                            linea.mes() == null ? null : linea.mes().toString())
                    .set(DSL.field("consumo", BigDecimal.class), linea.consumo())
                    .set(DSL.field("monto", BigDecimal.class), linea.monto())
                    .set(DSL.field("moneda", String.class), moneda)
                    .execute();
        }
    }

    public Optional<UUID> facturaDe(DSLContext dsl, UUID cuentaId, String periodo) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name(ESQUEMA, "factura_publicidad")))
                .where(DSL.field("cuenta_publicitaria_id", UUID.class).eq(cuentaId))
                .and(DSL.field("periodo", String.class).eq(periodo))
                .fetchOptional(f -> f.get("id", UUID.class));
    }

    /**
     * La factura del periodo, **completa desde el insert**.
     *
     * <p>{@code factura_publicidad} es append-only (R-AUD-01): su estado no se puede
     * mover despues y {@code factura_electronica_id} no se puede completar mas tarde: son del alta o no son.
     * {@code cuenta_por_cobrar_id} queda vacia: la cuenta la abre {@code erp} y se encuentra por su origen.
     *
     * <p>El comprobante lo compara la base (R-PUB-41 y R-PUB-42): vive en {@code tarifas}, que este servicio no lee.
     */
    public UUID emitir(
            DSLContext dsl,
            UUID cuentaId,
            String periodo,
            BigDecimal montoTotal,
            String moneda,
            UUID facturaElectronicaId,
            String estado,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        var alta = dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "factura_publicidad")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("cuenta_publicitaria_id", UUID.class), cuentaId)
                .set(DSL.field("periodo", String.class), periodo)
                .set(DSL.field("monto_total", BigDecimal.class), montoTotal)
                .set(DSL.field("moneda", String.class), moneda)
                .set(DSL.field("factura_electronica_id", UUID.class), facturaElectronicaId)
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("generada_en", OffsetDateTime.class), ahora);
        try {
            alta.execute();
        } catch (DataAccessException rechazo) {
            String mensaje = String.valueOf(rechazo.getMessage());
            if (mensaje.contains("R-PUB-50")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(114, 4), "El mes " + periodo + " todavia no termino: no se liquida.");
            }
            if (mensaje.contains("uq_factura_publicidad_comprobante")) {
                throw new ErrorDeNegocio(CodigoError.de(114, 8), "Ese comprobante fiscal ya respalda otra factura.");
            }
            if (mensaje.contains("R-PUB-42")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(114, 9),
                        "El comprobante fiscal no corresponde a esta factura: revisa su importe, su moneda y su estado.");
            }
            throw rechazo;
        }
        return id;
    }
}
