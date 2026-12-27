package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DescripcionDeMovimientoTest {

    @Test
    @DisplayName("el pago por QR en un local no se lee como una compra en la tienda, de ninguno de los dos lados")
    void qrEnElLocal() {
        assertThat(DescripcionDeMovimiento.de("COMPRA_A_ALIADO", false, DescripcionDeMovimiento.PAGO_EN_UN_NEGOCIO))
                .isEqualTo("Pago en un negocio");
        assertThat(DescripcionDeMovimiento.de("COMPRA_A_ALIADO", true, DescripcionDeMovimiento.COBRO_EN_EL_LOCAL))
                .isEqualTo("Cobro por QR en el local");
    }

    @Test
    @DisplayName("la compra en la tienda sigue diciendo compra o venta en la tienda")
    void compraEnLaTienda() {
        assertThat(DescripcionDeMovimiento.de("COMPRA_A_ALIADO", false, "Compra en la tienda de aliados"))
                .isEqualTo("Compra en la tienda");
        assertThat(DescripcionDeMovimiento.de("COMPRA_A_ALIADO", true, null)).isEqualTo("Venta en la tienda");
    }
}
