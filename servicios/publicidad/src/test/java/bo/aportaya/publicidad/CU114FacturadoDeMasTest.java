package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-114 · nada se cobra dos veces: ni con facturas viejas que pusieron un consumo en otro mes, ni con dos pedidos a la vez. */
class CU114FacturadoDeMasTest extends EscenarioDeLiquidacion {

    @Test
    @DisplayName(
            "rechaza · con un mes facturado de mas, la cuenta no se liquida y el mes sale en la lista con su importe")
    void facturadaDeMas() {
        // Una vista de fin de enero que una factura vieja puso en febrero: enero le falta 40, a febrero le sobran.
        consumir(ENERO, "100", "BOB");
        facturaDeAntes(ENERO, "100.00");
        consumir(ENERO, "40", "BOB");
        consumir(FEBRERO, "50", "BOB");
        facturaDeAntes(FEBRERO, "90.00");
        consumir(MARZO, "10", "BOB");

        assertThatThrownBy(() -> liquidar(MARZO)).hasMessageContaining("nota de credito");
        assertThat(comoServicio(() -> liquidacionCU.consumoDelPeriodo(cuentaId, MARZO.toString(), operaciones))
                        .cuentaFrenada())
                .as("se dice antes de intentarlo")
                .isTrue();

        assertThat(pendientes())
                .extracting(
                        p -> p.mes() + " " + p.pendiente().stripTrailingZeros().toPlainString())
                .containsExactly("2026-01 40", "2026-02 -40", "2026-03 10");
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("cuadre · un mes salteado se liquida despues del siguiente, sin confundirlo con uno facturado de mas")
    void mesSalteado() {
        consumir(ENERO, "100", "BOB");
        consumir(FEBRERO, "30", "BOB");
        assertThat(liquidar(FEBRERO).montoTotal()).isEqualByComparingTo("30.00");
        assertThat(liquidar(ENERO).montoTotal()).isEqualByComparingTo("100.00");
        assertThat(pendientes()).isEmpty();
    }

    @Test
    @DisplayName("concurrencia · dos meses de la cuenta liquidados a la vez cobran lo atrasado una sola vez")
    void dosMesesALaVez() throws Exception {
        consumir(ENERO, "100", "BOB");
        liquidar(ENERO);
        consumir(ENERO, "40", "BOB");
        consumir(FEBRERO, "10", "BOB");
        consumir(MARZO, "20", "BOB");
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            List<Callable<CU114LiquidarPublicidad.Salida>> tareas = List.of(FEBRERO, MARZO).stream()
                    .<Callable<CU114LiquidarPublicidad.Salida>>map(mes -> () -> {
                        barrera.await();
                        return liquidar(mes);
                    })
                    .toList();
            BigDecimal total = BigDecimal.ZERO;
            for (var hecha : hilos.invokeAll(tareas)) {
                total = total.add(hecha.get().montoTotal());
            }
            assertThat(total).isEqualByComparingTo("70.00");
        }
        assertThat(pendientes()).isEmpty();
    }
}
