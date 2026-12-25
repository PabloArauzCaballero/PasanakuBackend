package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.web.RespuestasDeSocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-148 · el portal decide si deja retirar mirando la cuenta bancaria que viene en la billetera del negocio. */
class CU148CuentaParaRetirarTest extends BaseDeRetiroDeSocio {

    @Test
    @DisplayName("rls · ADMIN ve en la billetera la cuenta donde se paga, con su verificación; sin cuenta, nula")
    void adminLaVe() {
        assertThat(RespuestasDeSocio.billetera(billetera()).getCuentaBancaria()).isNull();

        var id = cuentaLista();

        var cuenta = RespuestasDeSocio.billetera(billetera()).getCuentaBancaria();
        assertThat(cuenta.getInstrumentoId()).isEqualTo(id);
        assertThat(cuenta.getEstadoVerificacion().getValue()).isEqualTo("VERIFICADO");
        assertThat(cuenta.getEntidadFinanciera()).isEqualTo("Banco Sintetico");
        assertThat(cuenta.getEnmascarado()).startsWith("*");
        assertThat(cuenta.getBloqueadoHasta()).isNotNull();
    }

    @Test
    @DisplayName("rls · VENTAS ve el saldo y no la cuenta bancaria: retirar es de ADMIN")
    void ventasNoLaVe() {
        cuentaLista();
        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        var b = RespuestasDeSocio.billetera(billetera());
        assertThat(b.getCuentaBancaria()).isNull();
        assertThat(b.getDisponible()).isNotNull();
    }
}
