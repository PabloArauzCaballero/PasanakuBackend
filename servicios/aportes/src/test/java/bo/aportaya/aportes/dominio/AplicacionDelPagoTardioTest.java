package bo.aportaya.aportes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.AplicarPagoTardio;
import bo.aportaya.aportes.aplicacion.DeudaConElFondo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F3.S1.M6 · el pago tardio nunca queda sin aplicar; contra un doble de `garantia` en tres niveles (regla 65). */
class AplicacionDelPagoTardioTest {

    private static Dinero bob(String m) {
        return Dinero.de(m, Moneda.BOB);
    }

    private static AplicarPagoTardio servicio(DeudaConElFondo d) {
        return new AplicarPagoTardio(d);
    }

    @Test
    @DisplayName("correcto · pago 350 con deuda 300 y cuota 500: 300 a la deuda, 50 a la cuota, suma = pago")
    void primeroLaDeuda() {
        var r = servicio((p, m) -> Optional.of(bob("300.00")))
                .ejecutar(UUID.randomUUID(), bob("350.00"), bob("500.00"));
        assertThat(r.aLaDeudaConElFondo()).isEqualTo(bob("300.00"));
        assertThat(r.aLaCuota()).isEqualTo(bob("50.00"));
        assertThat(r.aLaBilletera()).isEqualTo(bob("0.00"));
        assertThat(r.total()).isEqualTo(bob("350.00"));
    }

    @Test
    @DisplayName("correcto · sin deuda con el fondo todo va a la cuota pendiente")
    void sinDeuda() {
        var r = servicio((p, m) -> Optional.of(bob("0.00"))).ejecutar(UUID.randomUUID(), bob("200.00"), bob("500.00"));
        assertThat(r.aLaCuota()).isEqualTo(bob("200.00"));
        assertThat(r.aLaDeudaConElFondo()).isEqualTo(bob("0.00"));
    }

    @Test
    @DisplayName("limite · pago menor que la deuda, igual a deuda+cuota y con sobrante: la suma siempre es el pago")
    void bordes() {
        var chico = AplicacionDelPagoTardio.repartir(bob("100.00"), bob("300.00"), bob("500.00"));
        assertThat(chico.aLaDeudaConElFondo()).isEqualTo(bob("100.00"));
        assertThat(chico.aLaCuota()).isEqualTo(bob("0.00"));

        var justo = AplicacionDelPagoTardio.repartir(bob("800.00"), bob("300.00"), bob("500.00"));
        assertThat(justo.aLaBilletera()).isEqualTo(bob("0.00"));
        assertThat(justo.total()).isEqualTo(bob("800.00"));

        var sobra = AplicacionDelPagoTardio.repartir(bob("900.01"), bob("300.00"), bob("500.00"));
        assertThat(sobra.aLaBilletera()).isEqualTo(bob("100.01"));
        assertThat(sobra.total()).isEqualTo(bob("900.01"));

        var cero = AplicacionDelPagoTardio.repartir(bob("0.00"), bob("300.00"), bob("500.00"));
        assertThat(cero.total()).isEqualTo(bob("0.00"));
    }

    @Test
    @DisplayName("invalido · garantia no responde (vacio, 500 o timeout): AP-CU21-07, no se asume «no debe»")
    void garantiaCaida() {
        assertThatThrownBy(() ->
                        servicio((p, m) -> Optional.empty()).ejecutar(UUID.randomUUID(), bob("100.00"), bob("500.00")))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThatThrownBy(() -> servicio((p, m) -> {
                            throw new IllegalStateException("timeout");
                        })
                        .ejecutar(UUID.randomUUID(), bob("100.00"), bob("500.00")))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("invalido · importes negativos o monedas distintas se rechazan")
    void entradaInvalida() {
        assertThatThrownBy(() -> AplicacionDelPagoTardio.repartir(bob("-1.00"), bob("0.00"), bob("1.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        AplicacionDelPagoTardio.repartir(bob("10.00"), Dinero.de("5.00", Moneda.USD), bob("1.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
