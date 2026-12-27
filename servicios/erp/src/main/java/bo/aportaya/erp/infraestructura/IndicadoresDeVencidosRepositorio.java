package bo.aportaya.erp.infraestructura;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · lo vencido sin cobrar ni pagar, del auxiliar de {@code erp} (no del mayor). Los documentos son append-only: lo que
 * falta se deriva restando los cobros o pagos fechados antes del cierre, sin los anulados (misma regla que los listados).
 */
@Repository
public class IndicadoresDeVencidosRepositorio {

    /** Lo que falta, de cuantos documentos, por moneda. */
    public record Vencido(BigDecimal total, long documentos) {}

    private static final String POR_COBRAR =
            """
            SELECT d.tercero_comercial_id AS quien,
                   d.monto - d.monto_cobrado
                   - COALESCE((SELECT sum(k.monto) FROM erp.cobro_cuenta_por_cobrar k
                                WHERE k.cuenta_por_cobrar_id = d.id AND k.fecha_cobro < ?::timestamptz
                                  AND NOT erp.fn_ctb_anulado('COBRO', k.id)), 0) AS falta
              FROM erp.cuenta_por_cobrar d
             WHERE d.moneda = ? AND d.fecha_vencimiento <= ? AND d.estado <> 'INCOBRABLE'
               AND NOT erp.fn_ctb_anulado('CUENTA_POR_COBRAR', d.id)
            """;

    private static final String POR_PAGAR =
            """
            SELECT d.tercero_comercial_id AS quien,
                   d.monto - d.monto_pagado
                   - COALESCE((SELECT sum(p.monto) FROM erp.pago_a_proveedor p
                                WHERE p.factura_proveedor_id = d.id AND p.fecha_pago < ?::timestamptz
                                  AND NOT erp.fn_ctb_anulado('PAGO', p.id)), 0) AS falta
              FROM erp.factura_proveedor d
             WHERE d.moneda = ? AND d.fecha_vencimiento <= ? AND d.estado <> 'ANULADA'
               AND NOT erp.fn_ctb_anulado('FACTURA', d.id)
            """;

    // Se arman una sola vez y solo con constantes: nada de afuera entra al texto de la consulta.
    private static final String SUMA =
            """
            SELECT COALESCE(sum(x.falta), 0), count(*) FROM (%s) x WHERE x.falta > 0
            """;

    private static final String POR_TERCERO =
            """
            SELECT x.quien, x.falta FROM (%s) x WHERE x.falta > 0
            """;

    private static final String SUMA_POR_COBRAR = SUMA.formatted(POR_COBRAR);
    private static final String SUMA_POR_PAGAR = SUMA.formatted(POR_PAGAR);
    private static final String CLIENTES = POR_TERCERO.formatted(POR_COBRAR);
    private static final String PROVEEDORES = POR_TERCERO.formatted(POR_PAGAR);

    public Vencido porCobrar(DSLContext dsl, LocalDate cierre, OffsetDateTime fin, String moneda) {
        return sumar(dsl, SUMA_POR_COBRAR, cierre, fin, moneda);
    }

    public Vencido porPagar(DSLContext dsl, LocalDate cierre, OffsetDateTime fin, String moneda) {
        return sumar(dsl, SUMA_POR_PAGAR, cierre, fin, moneda);
    }

    public PersonasDetras clientes(DSLContext dsl, LocalDate cierre, OffsetDateTime fin, String moneda) {
        return terceros(dsl, CLIENTES, cierre, fin, moneda);
    }

    public PersonasDetras proveedores(DSLContext dsl, LocalDate cierre, OffsetDateTime fin, String moneda) {
        return terceros(dsl, PROVEEDORES, cierre, fin, moneda);
    }

    private static Vencido sumar(DSLContext dsl, String consulta, LocalDate cierre, OffsetDateTime fin, String moneda) {
        Record r = dsl.fetchSingle(consulta, fin, moneda, cierre);
        return new Vencido(r.get(0, BigDecimal.class), r.get(1, Long.class));
    }

    private static PersonasDetras terceros(
            DSLContext dsl, String consulta, LocalDate cierre, OffsetDateTime fin, String moneda) {
        return PersonasDetras.deImportes(dsl, DSL.resultQuery(consulta, fin, moneda, cierre));
    }
}
