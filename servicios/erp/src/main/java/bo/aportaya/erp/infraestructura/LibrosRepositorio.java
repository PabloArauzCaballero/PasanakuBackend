package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.RenglonDeLibro;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Los libros de compras y ventas de un mes: leen los documentos del ERP, no escriben nada. */
@Component
public class LibrosRepositorio {

    public List<RenglonDeLibro> compras(DSLContext dsl, LocalDate desde, LocalDate hasta, int limite) {
        return dsl.fetch(
                        """
                SELECT f.id, 'FACTURA_DE_PROVEEDOR' AS clase, f.fecha_emision AS fecha, f.numero_factura AS numero,
                       t.razon_social, t.numero_documento, f.monto, f.iva_declarado, f.moneda,
                       erp.fn_ctb_anulado('FACTURA', f.id) AS anulada
                  FROM erp.factura_proveedor f
                  JOIN erp.tercero_comercial t ON t.id = f.tercero_comercial_id
                 WHERE f.fecha_emision >= ?::date AND f.fecha_emision < ?::date
                 ORDER BY f.fecha_emision, f.id
                 LIMIT ?
                """,
                        desde,
                        hasta,
                        limite)
                .map(LibrosRepositorio::renglon);
    }

    /** Las ventas van por el dia en que se abrieron; las abiertas antes de guardarlo no tienen fecha y no se inventa. */
    public List<RenglonDeLibro> ventas(DSLContext dsl, LocalDate desde, LocalDate hasta, int limite) {
        return dsl.fetch(
                        """
                SELECT v.* FROM (
                  SELECT c.id, 'CUENTA_POR_COBRAR' AS clase, (c.abierta_en AT TIME ZONE 'America/La_Paz')::date AS fecha,
                         NULL::varchar AS numero, t.razon_social, t.numero_documento, c.monto, NULL::numeric AS iva_declarado,
                         c.moneda, erp.fn_ctb_anulado('CUENTA_POR_COBRAR', c.id) AS anulada
                    FROM erp.cuenta_por_cobrar c
                    LEFT JOIN erp.tercero_comercial t ON t.id = c.tercero_comercial_id
                  UNION ALL
                  SELECT n.id, 'NOTA_DE_CREDITO', (n.emitida_en AT TIME ZONE 'America/La_Paz')::date,
                         NULL, t.razon_social, t.numero_documento, -n.monto, NULL, n.moneda, false
                    FROM erp.nota_de_credito n
                    JOIN erp.cuenta_por_cobrar c ON c.id = n.cuenta_por_cobrar_id
                    LEFT JOIN erp.tercero_comercial t ON t.id = c.tercero_comercial_id) v
                 WHERE v.fecha >= ?::date AND v.fecha < ?::date
                 ORDER BY v.fecha, v.id
                 LIMIT ?
                """,
                        desde,
                        hasta,
                        limite)
                .map(LibrosRepositorio::renglon);
    }

    /** Las cuentas por cobrar sin fecha de apertura: no entran en ningun mes y hay que decirlo. */
    public int ventasSinFecha(DSLContext dsl) {
        return dsl.fetchOne("SELECT count(*) FROM erp.cuenta_por_cobrar WHERE abierta_en IS NULL")
                .get(0, Integer.class);
    }

    private static RenglonDeLibro renglon(Record f) {
        return new RenglonDeLibro(
                f.get("id", UUID.class),
                f.get("clase", String.class),
                f.get("fecha", LocalDate.class),
                f.get("numero", String.class),
                f.get("razon_social", String.class),
                f.get("numero_documento", String.class),
                f.get("monto", BigDecimal.class),
                f.get("iva_declarado", BigDecimal.class),
                f.get("moneda", String.class).strip(),
                f.get("anulada", Boolean.class));
    }
}
