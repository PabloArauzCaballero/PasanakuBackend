package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.aplicacion.CU101Presupuestar.EntradaPresupuesto;
import bo.aportaya.erp.aplicacion.CU101Presupuestar.Partida;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-103 · La factura que llega cuando su mes ya cerro. Criterio provisional, a confirmar con Contabilidad. */
class CU103MesCerradoTest extends EscenarioDeFactura {

    @Test
    @DisplayName(
            "Dado un período contable cerrado · Cuando se registra una factura con fecha de emisión dentro de ese período · Entonces queda cargada con su fecha original, cuenta en el primer mes abierto y el período cerrado no cambia")
    void entraEnElMesAbierto() {
        UUID cuenta = fixtura.cuenta("5101-" + anio, "EGRESO", "DEUDORA");
        var partidas = List.of(
                new Partida(cuenta, idDelPeriodo(1), new BigDecimal("9000.00")),
                new Partida(cuenta, idDelPeriodo(2), new BigDecimal("9000.00")));
        transaccion.execute(t -> presupuestoCU.crear(
                new EntradaPresupuesto(
                        fixtura.centroDeCosto("CC-103-" + anio, "AREA"), ejercicioId, "Ensayo", "BOB", partidas),
                aprobador));
        periodoCU.cerrarPeriodo(new EntradaCierre(idDelPeriodo(1), "Cierre"), aprobador);
        String sellado = delMesCerrado();

        var base = factura("5000.00", enPeriodo(1));
        var cargada = transaccion.execute(t -> facturaCU.registrar(
                new EntradaFactura(
                        base.terceroId(),
                        base.ordenCompraId(),
                        base.centroCostoId(),
                        base.numeroFactura(),
                        base.emision(),
                        base.vencimiento(),
                        base.monto(),
                        base.moneda(),
                        cuenta,
                        false),
                cargador));

        assertThat(dslFixtura
                        .fetchOne("SELECT fecha_emision FROM erp.factura_proveedor WHERE id = ?", cargada.facturaId())
                        .get(0, LocalDate.class))
                .isEqualTo(enPeriodo(1));
        assertThat(ejecutado(cuenta, 1)).isEqualByComparingTo("0.00");
        assertThat(ejecutado(cuenta, 2)).isEqualByComparingTo("5000.00");
        assertThat(delMesCerrado()).isEqualTo(sellado);
    }

    private String delMesCerrado() {
        return dslFixtura
                .fetch(
                        """
                        SELECT p.*, c.* FROM erp.periodo_contable p
                          JOIN erp.cierre_periodo_contable c ON c.periodo_contable_id = p.id WHERE p.id = ?
                        """,
                        idDelPeriodo(1))
                .formatCSV();
    }

    private BigDecimal ejecutado(UUID cuenta, int mes) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT monto_ejecutado FROM erp.partida_presupuestaria
                         WHERE cuenta_contable_id = ? AND periodo_contable_id = ?
                        """,
                        cuenta,
                        idDelPeriodo(mes))
                .get(0, BigDecimal.class);
    }
}
