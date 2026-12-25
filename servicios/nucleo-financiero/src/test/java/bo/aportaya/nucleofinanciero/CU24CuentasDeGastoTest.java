package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio.Gasto;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que el ERP ofrece como cuenta de gasto es lo que despues se puede asentar, ni mas ni menos. */
class CU24CuentasDeGastoTest extends BaseDeHechosDelErp {

    private final CuentaContableRepositorio plan = new CuentaContableRepositorio();

    @Test
    @DisplayName("cuadre · cada cuenta del plan esta en la lista si, y solo si, una factura se puede asentar en ella")
    void lasMismas() {
        var listadas =
                plan.gastosDeMovimiento(dsl, "BOB").stream().map(Gasto::id).toList();
        var todas =
                dsl.fetch("SELECT id FROM nucleo_financiero.cuenta_contable").getValues(0, UUID.class);

        assertThat(listadas).contains(gasto).doesNotContain(proveedores, banco, ingreso);
        assertThat(todas).allSatisfy(id -> assertThat(
                        plan.gastoDeMovimiento(dsl, id, "BOB").isPresent())
                .as("cuenta %s", id)
                .isEqualTo(listadas.contains(id)));
    }
}
