package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio.EntradaCuenta;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 181 · repetir con la misma clave un retiro del negocio ya pedido: sale el mismo, cambie lo que cambie. */
class CU149RetiroRepetidoTest extends BaseDeRetiroDeSocio {

    private final String clave = UUID.randomUUID().toString();

    private UUID registrarOtra() {
        return cuentaCU.registrar(
                        socio,
                        new EntradaCuenta(
                                "Banco Sintetico", numeroSintetico(), "Comercial Sintetica S.R.L.", "1020304050"),
                        UUID.randomUUID().toString(),
                        QuienOpera.OPERADOR,
                        "token-sintetico",
                        contextoDe(usuario()))
                .id();
    }

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                cuentaDelSocio);
    }

    @Test
    @DisplayName(
            "reintento: aunque la cuenta del negocio cambio y no esta verificada, el codigo falte o la bandera se apague, sale el mismo retiro con su destino")
    void elMismo() {
        cuentaLista();
        var primero = retirar("100.00", clave);
        registrarOtra();

        for (var cu : new Object[][] {{retirosCU, STEP_UP_VALIDO}, {retirosCU, null}, {retiros(false), null}}) {
            var otra = retirar(
                    (bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio) cu[0],
                    "100.00",
                    (String) cu[1],
                    clave);
            assertThat(otra).isEqualTo(primero);
        }
        assertThat(ordenes()).isEqualTo(1);
        assertThatThrownBy(() -> retirar("100.01", clave))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU11-13"));
    }

    @Test
    @DisplayName("rechaza mostrar el retiro repetido a quien ya no puede ver los del negocio; VENTAS puede")
    void permisoParaVerlo() {
        cuentaLista();
        var primero = retirar("100.00", clave);

        representacion.veredicto.set(new Representa(RolDelSocio.VENTAS, "ACTIVO"));
        assertThat(retirar("100.00", clave)).isEqualTo(primero);
        representacion.veredicto.set(new Representa(RolDelSocio.ATENCION, "ACTIVO"));
        assertThatThrownBy(() -> retirar("100.00", clave)).hasMessageNotContaining("100.00");
        representacion.veredicto.set(new NoRepresenta());
        assertThatThrownBy(() -> retirar("100.00", clave)).hasMessageNotContaining("100.00");
        assertThat(ordenes()).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: la clave de otro negocio no encuentra nada")
    void deOtroNegocio() {
        cuentaLista();
        retirar("100.00", clave);
        socio = UUID.randomUUID();

        assertThatThrownBy(() -> retirar("100.00", clave))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU11-01"));
    }
}
