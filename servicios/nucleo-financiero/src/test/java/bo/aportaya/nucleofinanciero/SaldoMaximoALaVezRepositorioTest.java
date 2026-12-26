package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** Condicion 92 · dos entradas al borde del maximo a la vez, con transacciones reales: entra una sola. */
class SaldoMaximoALaVezRepositorioTest extends BaseDeSaldoMaximo {

    @RepeatedTest(5)
    @DisplayName("dos cargas al borde: queda una sola orden")
    void dosCargas() throws Exception {
        maximo(NIVEL, "600.00");
        UUID cuenta = billeteraCon("500.00");
        assertThat(aLaVez(() -> cargar(cuenta, "80.00"), () -> cargar(cuenta, "80.00")))
                .containsExactly("AP-CU10-02");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_recarga WHERE cuenta_billetera_id = ? AND estado = 'PENDIENTE'",
                        cuenta))
                .isEqualTo(1);
    }

    @RepeatedTest(5)
    @DisplayName("dos personas le mandan a la vez: entra una y a la otra no se le mueve nada")
    void dosTransferencias() throws Exception {
        maximo(NIVEL, "600.00");
        UUID recibe = billeteraCon("500.00");
        UUID una = billeteraCon("80.00");
        UUID otra = billeteraCon("80.00");
        assertThat(aLaVez(() -> transferir(una, recibe, "80.00"), () -> transferir(otra, recibe, "80.00")))
                .containsExactly("AP-CU12-03");
        assertThat(saldo(recibe)).isEqualByComparingTo("580.00");
        assertThat(saldo(una).add(saldo(otra))).isEqualByComparingTo("80.00");
    }

    @RepeatedTest(5)
    @DisplayName("una carga y una transferencia a la vez: entra una sola")
    void unaYUna() throws Exception {
        maximo(NIVEL, "600.00");
        UUID recibe = billeteraCon("500.00");
        UUID envia = billeteraCon("80.00");
        assertThat(aLaVez(() -> cargar(recibe, "80.00"), () -> transferir(envia, recibe, "80.00")))
                .hasSize(1);
    }

    @Test
    @DisplayName("la misma persona probando ocho importes a la vez: no se anotan mas rechazos que el tope")
    void intentosALaVez() throws Exception {
        maximo(NIVEL, "600.00");
        UUID recibe = billeteraCon("600.00");
        UUID curioso = billeteraCon("80.00");
        var pruebas = new Runnable[8];
        java.util.Arrays.fill(pruebas, (Runnable) () -> transferir(curioso, recibe, "10.00"));
        assertThat(aLaVez(pruebas)).hasSize(8).containsOnly("AP-CU12-03");
        assertThat(rechazosAnotados(curioso, recibe)).isEqualTo(3);
    }
}
