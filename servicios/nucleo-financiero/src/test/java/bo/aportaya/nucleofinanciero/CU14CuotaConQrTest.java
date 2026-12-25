package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ReversaDirecta;
import bo.aportaya.nucleofinanciero.infraestructura.PagosSinReversaDirectaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-14 · la reversa a mano de una cuota segun como se pago, con el rol real. La ruta exige esta puerta al pedir y al autorizar. */
class CU14CuotaConQrTest extends BaseDeReparto {

    private void exigir(boolean habilitada, UUID transaccion) {
        var puerta = new ReversaDirecta(new Datos(dsl), new PagosSinReversaDirectaRepositorio(), false, habilitada);
        conRolReal(() -> {
            puerta.exigirPermitida(transaccion, operadorDe(fixtura.usuario()));
            return null;
        });
    }

    private UUID pagada(String monto, String canal) {
        return procesar(cobrado(aporte("1000.00"), monto, "BOB", canal))
                .transaccionId()
                .orElseThrow();
    }

    @Test
    @DisplayName(
            "Dada una cuota pagada con QR · Cuando alguien pide o autoriza a mano su reversa · Entonces se rechaza con AP-CU14-13 y no se mueve saldo, y una pagada con saldo se reversa como siempre")
    void segunComoSePago() {
        UUID conQr = pagada("50.00", "QR_INTEROPERABLE");

        assertThatThrownBy(() -> exigir(false, conQr))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU14-13"))
                .hasMessageContaining("Finanzas");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id = ?",
                        conQr))
                .isZero();
        assertThatCode(() -> exigir(false, pagada("50.00", "BILLETERA_MOVIL"))).doesNotThrowAnyException();
        assertThatCode(() -> exigir(true, conQr)).as("con el interruptor").doesNotThrowAnyException();
    }
}
