package bo.aportaya.aportes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M6 · el reparto de un pago tardio: fondo, cuota, a favor. Tres niveles: correcto (la deuda se salda y la cuota se
 * cubre), limite (deuda cero; deuda igual al pago; cuota igual a lo que sobra; centimos), invalido (importes negativos). En
 * todos, la suma de las tres partes es EXACTAMENTE el pago: nada queda sin aplicar y nada se inventa.
 */
class RepartoDelPagoTardioTest {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static void sumaIgualAlPago(RepartoDelPagoTardio r, Dinero pagado) {
        assertThat(r.aFondo().mas(r.aCuota()).mas(r.aFavor())).isEqualTo(pagado);
        assertThat(r.aFondo().esNegativo()
                        || r.aCuota().esNegativo()
                        || r.aFavor().esNegativo())
                .isFalse();
    }

    @Test
    @DisplayName(
            "correcto: pago de 250 con deuda de 100 y cuota pendiente de 100 → 100 al fondo, 100 a la cuota, 50 a favor")
    void fondoCuotaYAFavor() {
        var r = RepartoDelPagoTardio.repartir(bob("250.00"), bob("100.00"), bob("100.00"));
        assertThat(r.aFondo()).isEqualTo(bob("100.00"));
        assertThat(r.aCuota()).isEqualTo(bob("100.00"));
        assertThat(r.aFavor()).isEqualTo(bob("50.00"));
        sumaIgualAlPago(r, bob("250.00"));
    }

    @Test
    @DisplayName(
            "limite: sin deuda va a la cuota y lo que sobra a favor; deuda igual al pago deja todo en el fondo; cuota cero va todo a favor")
    void bordes() {
        var sinDeuda = RepartoDelPagoTardio.repartir(bob("250.00"), bob("0.00"), bob("250.00"));
        assertThat(sinDeuda.aCuota()).isEqualTo(bob("250.00"));
        assertThat(sinDeuda.aFondo().esCero()).isTrue();
        assertThat(sinDeuda.aFavor().esCero()).isTrue();
        sumaIgualAlPago(sinDeuda, bob("250.00"));

        var todoAlFondo = RepartoDelPagoTardio.repartir(bob("250.00"), bob("250.00"), bob("80.00"));
        assertThat(todoAlFondo.aFondo()).isEqualTo(bob("250.00"));
        assertThat(todoAlFondo.aCuota().esCero()).isTrue();
        assertThat(todoAlFondo.aFavor().esCero()).isTrue();

        var deudaMayor = RepartoDelPagoTardio.repartir(bob("250.00"), bob("900.00"), bob("80.00"));
        assertThat(deudaMayor.aFondo()).isEqualTo(bob("250.00"));
        sumaIgualAlPago(deudaMayor, bob("250.00"));

        var todoAFavor = RepartoDelPagoTardio.repartir(bob("250.00"), bob("0.00"), bob("0.00"));
        assertThat(todoAFavor.aFavor()).isEqualTo(bob("250.00"));
        sumaIgualAlPago(todoAFavor, bob("250.00"));

        var centimo = RepartoDelPagoTardio.repartir(bob("0.01"), bob("0.01"), bob("0.01"));
        assertThat(centimo.aFondo()).isEqualTo(bob("0.01"));
        sumaIgualAlPago(centimo, bob("0.01"));
    }

    @Test
    @DisplayName("invalido: un pago, una deuda o un pendiente negativos se rechazan")
    void negativos() {
        assertThatThrownBy(() -> RepartoDelPagoTardio.repartir(bob("-1.00"), bob("0.00"), bob("0.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RepartoDelPagoTardio.repartir(bob("1.00"), bob("-0.01"), bob("0.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RepartoDelPagoTardio.repartir(bob("1.00"), bob("0.00"), bob("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
