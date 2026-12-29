package bo.aportaya.tarifas.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IvaDeLaNotaTest {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("cuadre: tres devoluciones parciales suman exactamente el IVA facturado")
    void noSePierdeElCentavo() {
        // Factura de 10,50 con IVA 1,37, devuelta en tres partes de 3,50: 0,457 cada una.
        Dinero antes = bob("0.00");
        Dinero suma = bob("0.00");
        for (int i = 0; i < 3; i++) {
            suma = suma.mas(IvaDeLaNota.de(bob("1.37"), bob("10.50"), antes, bob("3.50")));
            antes = antes.mas(bob("3.50"));
        }
        assertThat(suma).isEqualTo(bob("1.37"));
    }

    @Test
    @DisplayName("borde: devolver todo de una lleva todo el IVA, y una factura sin IVA no lleva nada")
    void bordes() {
        assertThat(IvaDeLaNota.de(bob("1.37"), bob("10.50"), bob("0.00"), bob("10.50")))
                .isEqualTo(bob("1.37"));
        assertThat(IvaDeLaNota.de(bob("0.00"), bob("10.50"), bob("0.00"), bob("5.00")))
                .isEqualTo(bob("0.00"));
    }
}
