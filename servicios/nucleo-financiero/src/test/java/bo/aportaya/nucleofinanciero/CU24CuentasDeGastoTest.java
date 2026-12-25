package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo.CuentaDeGasto;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDelPeriodoRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que el ERP ofrece como cuenta de gasto es lo que despues se puede asentar, ni mas ni menos. */
class CU24CuentasDeGastoTest extends BaseDeHechosDelErp {

    private final CuentaContableRepositorio plan = new CuentaContableRepositorio();

    /** Igual que en el servicio: con {@code svc_nucleo_financiero}, no con el dueño de la base. */
    private final ConsultarLibroDelPeriodo consulta =
            new ConsultarLibroDelPeriodo(datos, new LibroDelPeriodoRepositorio(), plan);

    @Test
    @DisplayName("cuadre · cada cuenta del plan esta en la lista si, y solo si, una factura se puede asentar en ella")
    void lasMismas() {
        var listadas = enSuTransaccion.execute(tx -> consulta.cuentasDeGasto(Moneda.BOB, como("SERVICIO_ERP"))).stream()
                .map(CuentaDeGasto::id)
                .toList();
        var todas =
                dsl.fetch("SELECT id FROM nucleo_financiero.cuenta_contable").getValues(0, UUID.class);

        assertThat(listadas).contains(gasto).doesNotContain(proveedores, banco, ingreso);
        assertThat(todas).allSatisfy(id -> assertThat(
                        plan.gastoDeMovimiento(dsl, id, "BOB").isPresent())
                .as("cuenta %s", id)
                .isEqualTo(listadas.contains(id)));
    }

    @Test
    @DisplayName("rechaza a una persona de Contabilidad: la lista es para el servicio del ERP")
    void soloElErp() {
        assertThatThrownBy(() -> consulta.cuentasDeGasto(Moneda.BOB, como("CONTABILIDAD")))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(UUID.randomUUID(), rol, new Traza("prueba"));
    }
}
