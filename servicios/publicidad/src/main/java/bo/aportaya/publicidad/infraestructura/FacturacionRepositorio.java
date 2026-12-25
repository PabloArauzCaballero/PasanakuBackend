package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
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

/** {@code factura_publicidad} y la suma del consumo que la origina. */
@Component
public class FacturacionRepositorio {

    private static final String ESQUEMA = "publicidad";

    /**
     * Lo que la cuenta consumio en el mes, por campana. Es la unica consulta del consumo: el total de la factura sale de
     * sumar estas filas, asi una impresion que entra en el medio no hace que las lineas y el total miren cosas distintas.
     *
     * <p>El mes se traduce a los dos instantes que lo limitan en la zona del negocio ({@link Reloj#ZONA}). Con
     * {@code to_char(marca, 'YYYY-MM')} lo decidia la zona de la SESION, que el driver fija con la de la JVM: un clic del
     * 30 de septiembre a las 21:00 en La Paz se facturaba en octubre si esa JVM estaba en UTC.
     *
     * <p>Un costo en una moneda distinta a la de la cuenta se avisa ({@link ConsumoDelMes#enOtraMoneda}): nunca se suma.
     */
    public ConsumoDelMes consumoPorCampana(DSLContext dsl, UUID cuentaId, YearMonth mes) {
        OffsetDateTime desde = mes.atDay(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        OffsetDateTime hasta =
                mes.plusMonths(1).atDay(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        var filas = dsl.resultQuery(
                        """
                        SELECT x.campana_id, SUM(x.costo) AS consumo, bool_or(x.moneda <> cta.moneda) AS otra_moneda
                          FROM (SELECT cj.campana_publicitaria_id AS campana_id, i.costo, i.moneda
                                  FROM publicidad.impresion_anuncio i
                                  JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                                  JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                                 WHERE i.costo > 0
                                   AND i.mostrada_en >= ?::timestamptz AND i.mostrada_en < ?::timestamptz
                                UNION ALL
                                SELECT cj.campana_publicitaria_id, cl.costo, cl.moneda
                                  FROM publicidad.clic_anuncio cl
                                  JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
                                  JOIN publicidad.anuncio a ON a.id = i.anuncio_id
                                  JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id
                                 WHERE cl.costo > 0
                                   AND cl.clic_en >= ?::timestamptz AND cl.clic_en < ?::timestamptz) x
                          JOIN publicidad.campana_publicitaria c ON c.id = x.campana_id
                          JOIN publicidad.cuenta_publicitaria cta ON cta.id = c.cuenta_publicitaria_id
                         WHERE cta.id = ?
                         GROUP BY x.campana_id
                        """,
                        desde,
                        hasta,
                        desde,
                        hasta,
                        cuentaId)
                .fetch();
        return new ConsumoDelMes(
                filas.map(
                        f -> new ConsumoDeCampana(f.get("campana_id", UUID.class), f.get("consumo", BigDecimal.class))),
                filas.stream().anyMatch(f -> f.get("otra_moneda", Boolean.class)));
    }

    public record ConsumoDelMes(List<ConsumoDeCampana> porCampana, boolean enOtraMoneda) {}

    /** Las lineas nacen con la factura, en su misma transaccion, y tampoco se modifican. */
    public void detallar(DSLContext dsl, UUID facturaId, String moneda, List<Linea> lineas) {
        for (Linea linea : lineas) {
            dsl.insertInto(DSL.table(DSL.name(ESQUEMA, "linea_factura_publicidad")))
                    .set(DSL.field("id", UUID.class), UUID.randomUUID())
                    .set(DSL.field("factura_publicidad_id", UUID.class), facturaId)
                    .set(DSL.field("campana_publicitaria_id", UUID.class), linea.campanaId())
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
