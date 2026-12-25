package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-168 visto desde la compra (CU-139): donde se retira, contra PostgreSQL real con el rol del servicio. */
class CU168RetiroEnSucursalTest extends BaseDeCompras {

    @Test
    @DisplayName(
            "Dada una sucursal que pasa a INACTIVA · Cuando alguien intenta comprar para retirar ahí · Entonces la compra se rechaza y las compras anteriores la conservan")
    void sucursalQueCierra() {
        UUID sucursal = sucursal(socio, "ACTIVA");
        Vista anterior = comprarEn(oferta, sucursal);
        dslFixtura.execute("UPDATE publicidad.sucursal_socio SET estado = 'INACTIVA' WHERE id = ?", sucursal);
        assertThatThrownBy(() -> comprarEn(oferta, sucursal))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-11"));
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.compra_a_aliado WHERE id = ? AND sucursal_socio_id = ?",
                        anterior.compraId(),
                        sucursal))
                .isEqualTo(1);
        // Y se puede entregar igual: la persona ya pago para retirar ahi.
        assertThat(confirmar(anterior, UUID.randomUUID().toString(), representante)
                        .estado())
                .isEqualTo("PAGADA");
    }
}
