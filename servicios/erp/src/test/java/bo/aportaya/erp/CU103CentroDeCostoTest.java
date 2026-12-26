package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU101Presupuestar.EntradaPresupuesto;
import bo.aportaya.erp.aplicacion.CU101Presupuestar.Partida;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-103 · R-CTB-51: una factura gasta solo del presupuesto de su centro de costo. */
class CU103CentroDeCostoTest extends EscenarioDeFactura {

    private UUID cuenta;

    private UUID centroConPresupuesto(String codigo) {
        UUID centro = fixtura.centroDeCosto(codigo + anio, "AREA");
        transaccion.execute(t -> presupuestoCU.crear(
                new EntradaPresupuesto(
                        centro,
                        ejercicioId,
                        "Ensayo " + codigo,
                        "BOB",
                        List.of(new Partida(cuenta, idDelPeriodo(1), new BigDecimal("9000.00")))),
                aprobador));
        return centro;
    }

    private UUID cargar(UUID centro) {
        var b = factura("500.00", enPeriodo(1));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_erp");
            return facturaCU
                    .registrar(
                            new EntradaFactura(
                                    b.terceroId(),
                                    b.ordenCompraId(),
                                    centro,
                                    b.numeroFactura(),
                                    b.emision(),
                                    b.vencimiento(),
                                    b.monto(),
                                    b.moneda(),
                                    cuenta,
                                    false),
                            cargador)
                    .facturaId();
        });
    }

    private BigDecimal ejecutado(UUID centro) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT p.monto_ejecutado FROM erp.partida_presupuestaria p
                          JOIN erp.presupuesto b ON b.id = p.presupuesto_id WHERE b.centro_costo_id = ?
                        """,
                        centro)
                .get(0, BigDecimal.class);
    }

    private boolean sinAsignar(UUID factura) {
        var filtro = new Filtro<LocalDate>(List.of(), Optional.empty(), Optional.empty(), 100);
        return transaccion.execute(t -> listadosCU.facturas(filtro, cargador)).items().stream()
                .filter(f -> f.facturaProveedorId().equals(factura))
                .findFirst()
                .orElseThrow()
                .sinAsignar();
    }

    @Test
    @DisplayName(
            "cuadre · con dos areas y la misma cuenta, el gasto va a una sola; sin centro, queda sin asignar y se ve")
    void dosAreas() {
        cuenta = fixtura.cuenta("5102-" + anio, "EGRESO", "DEUDORA");
        UUID una = centroConPresupuesto("CC-A");
        UUID otra = centroConPresupuesto("CC-B");

        assertThat(sinAsignar(cargar(una))).isFalse();
        assertThat(ejecutado(una)).isEqualByComparingTo("500.00");
        assertThat(ejecutado(otra)).isEqualByComparingTo("0.00");

        assertThat(sinAsignar(cargar(null))).isTrue();
        assertThat(ejecutado(una).add(ejecutado(otra))).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("rechaza por R-CTB-51 · la base no deja cargar el gasto en la partida de otro centro")
    void otroCentro() {
        cuenta = fixtura.cuenta("5103-" + anio, "EGRESO", "DEUDORA");
        UUID una = centroConPresupuesto("CC-C");
        UUID otra = centroConPresupuesto("CC-D");
        String gasto =
                """
                INSERT INTO erp.ejecucion_presupuestaria
                    (factura_proveedor_id, partida_presupuestaria_id, movimiento, monto, moneda, registrada_en)
                SELECT ?, p.id, 'IMPUTACION', 500, 'BOB', now() FROM erp.partida_presupuestaria p
                  JOIN erp.presupuesto b ON b.id = p.presupuesto_id WHERE b.centro_costo_id = ?
                """;
        assertThat(rechazaLaBase(gasto, cargar(una), otra)).contains("R-CTB-51");
        assertThat(rechazaLaBase(gasto, cargar(null), una)).contains("R-CTB-51");
    }
}
