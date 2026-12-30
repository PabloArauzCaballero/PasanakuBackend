package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.FlujoDeCaja.Pendiente;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que falta cobrar y pagar, con su vencimiento. El saldo se deriva de los movimientos, como en los listados. */
@Component
public class PendientesDeCajaRepositorio {

    public List<Pendiente> pendientes(DSLContext dsl, String moneda) {
        return dsl.fetch(
                        """
                SELECT x.vencimiento, x.es_cobro, x.saldo FROM (
                  SELECT c.fecha_vencimiento AS vencimiento, true AS es_cobro,
                         c.monto - erp.fn_ctb_saldado('CUENTA_POR_COBRAR', c.id) AS saldo
                    FROM erp.cuenta_por_cobrar c
                   WHERE c.moneda = ? AND c.estado <> 'INCOBRABLE' AND NOT erp.fn_ctb_anulado('CUENTA_POR_COBRAR', c.id)
                  UNION ALL
                  SELECT f.fecha_vencimiento, false, f.monto - erp.fn_ctb_saldado('FACTURA', f.id)
                    FROM erp.factura_proveedor f
                   WHERE f.moneda = ? AND f.estado <> 'ANULADA' AND NOT erp.fn_ctb_anulado('FACTURA', f.id)) x
                 WHERE x.saldo > 0
                """,
                        moneda,
                        moneda)
                .map(f -> new Pendiente(
                        f.get("vencimiento", LocalDate.class),
                        f.get("es_cobro", Boolean.class),
                        f.get("saldo", BigDecimal.class)));
    }
}
