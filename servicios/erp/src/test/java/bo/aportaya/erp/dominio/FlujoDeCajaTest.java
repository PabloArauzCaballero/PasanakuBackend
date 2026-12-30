package bo.aportaya.erp.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.dominio.FlujoDeCaja.Pendiente;
import bo.aportaya.erp.dominio.LibroContable.MovimientoDelBanco;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FlujoDeCajaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 15);

    private static BigDecimal bs(String monto) {
        return new BigDecimal(monto);
    }

    @Test
    @DisplayName("el saldo proyectado arranca en el del mayor y lo vencido cae en el mes en curso, dicho aparte")
    void proyeccion() {
        var flujo = FlujoDeCaja.armar(
                bs("1000.00"),
                List.of(new MovimientoDelBanco(UUID.randomUUID(), HOY, bs("500.00"), bs("0.00"))),
                List.of(
                        new Pendiente(HOY.minusDays(40), true, bs("100.00")),
                        new Pendiente(HOY, false, bs("300.00")),
                        new Pendiente(HOY.plusMonths(1), false, bs("900.00")),
                        new Pendiente(HOY.plusYears(2), true, bs("7.00"))),
                HOY,
                2);

        assertThat(flujo.vencido().porCobrar()).isEqualByComparingTo("100.00");
        assertThat(flujo.previsto())
                .extracting(p -> p.saldoProyectado().toPlainString())
                .containsExactly("800.00", "-100.00");
        assertThat(flujo.realizado()).singleElement().satisfies(r -> assertThat(r.ingresos())
                .isEqualByComparingTo("500"));
    }

    @Test
    @DisplayName("sin movimientos ni pendientes, el saldo se mantiene")
    void vacio() {
        var flujo = FlujoDeCaja.armar(bs("10.00"), List.of(), List.of(), HOY, 3);

        assertThat(flujo.realizado()).isEmpty();
        assertThat(flujo.previsto()).hasSize(3).allSatisfy(p -> assertThat(p.saldoProyectado())
                .isEqualByComparingTo("10.00"));
    }
}
