package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.dominio.SaldoDeSocio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H2.S5.M3 (CU-148): los tres numeros de la billetera del socio, en tres niveles (regla 65). Sin base. */
class SaldoDeSocioTest {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("correcto: disponible = movimientos - retenido; en retiro y por liberar se informan aparte")
    void correcto() {
        var saldo = SaldoDeSocio.de(bob("300.00"), bob("100.00"), bob("100.00"), bob("45.50"));

        assertThat(saldo.disponible().monto()).isEqualByComparingTo("200.00");
        assertThat(saldo.enRetiro().monto()).isEqualByComparingTo("100.00");
        assertThat(saldo.porLiberar().monto()).isEqualByComparingTo("45.50");
    }

    @Test
    @DisplayName("limite: sin cuenta todo en cero salvo por liberar; todo retenido deja disponible en 0.00")
    void limite() {
        var sinCuenta = SaldoDeSocio.sinCuenta(Moneda.BOB, bob("10.00"));
        assertThat(sinCuenta.disponible().monto()).isEqualByComparingTo("0.00");
        assertThat(sinCuenta.enRetiro().monto()).isEqualByComparingTo("0.00");
        assertThat(sinCuenta.porLiberar().monto()).isEqualByComparingTo("10.00");

        var todoRetenido = SaldoDeSocio.de(bob("0.01"), bob("0.01"), bob("0.01"), bob("0.00"));
        assertThat(todoRetenido.disponible().monto()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("invalido: negativo, retiro mayor que lo retenido o monedas mezcladas no se arreglan: se rechazan")
    void invalido() {
        assertThatThrownBy(() -> SaldoDeSocio.de(bob("50.00"), bob("60.00"), bob("0.00"), bob("0.00")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("negativo");
        assertThatThrownBy(() -> SaldoDeSocio.de(bob("50.00"), bob("10.00"), bob("20.00"), bob("0.00")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("retiro");
        assertThatThrownBy(() -> SaldoDeSocio.de(bob("50.00"), Dinero.de("1.00", Moneda.USD), bob("0.00"), bob("0.00")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("monedas");
        assertThatThrownBy(() -> SaldoDeSocio.de(bob("50.00"), bob("-1.00"), bob("0.00"), bob("0.00")))
                .isInstanceOf(IllegalStateException.class);
    }
}
