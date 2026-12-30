package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte;
import bo.aportaya.aportes.aplicacion.CU21ConfirmarAporte.AporteAplicado;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * CU-21 · lo que pasa HOY con un aviso firmado que llega para una orden vencida o anulada. La regla de negocio esta
 * abierta (REPORTE de 2026-12-30-qr-cierre); esto fija que la plata recibida no se pierde ni se acredita dos veces.
 */
class CU21CuotaPorQrAvisoTardioTest extends BaseDeCuotaPorQr {

    @Autowired
    private CU21PagarConSaldo conSaldo;

    @Autowired
    private CU21ConfirmarAporte confirmar;

    private UUID pagarConSaldo() {
        var ctx = ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return conSaldo.pagarConSaldo(UUID.randomUUID().toString(), obligacion, Optional.empty(), true, ctx)
                .pagoId();
    }

    private int sinAplicar(String motivo) {
        return contar(
                """
SELECT count(*)::int FROM aportes.pago_sin_aplicar s JOIN aportes.orden_cobro o ON o.id = s.orden_cobro_id
 WHERE o.obligacion_id = ? AND s.motivo = ?""",
                obligacion,
                motivo);
    }

    private void cambiar(String asignaciones) {
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET " + asignaciones + " WHERE id = ?", obligacion);
    }

    @Test
    @DisplayName("HOY · orden vencida y cuota debida: se acredita, una sola vez aunque el aviso llegue dos veces")
    void vencidaSeAcredita() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        dslFixtura.execute(
                "UPDATE aportes.orden_cobro SET emitida_en = now() - interval '2 hours', expira_en = now() - interval '1 hour' WHERE obligacion_id = ?",
                obligacion);

        assertThat(avisar(referencia, "evt-v", "100.00").texto("estado")).isEqualTo("PROCESADO");
        assertThat(avisar(referencia, "evt-v", "100.00").texto("estado")).isEqualTo("DUPLICADO");
        assertThat(avisar(referencia, "evt-v2", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isEqualTo(1);
        assertThat(estadoDeLaCuota()).isEqualTo("PAGADO");
    }

    @Test
    @DisplayName("HOY · orden anulada y la cuota se sigue debiendo entera: se acredita")
    void anuladaYDebida() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        cambiar("monto_recargo = 5.00");

        assertThat(avisar(referencia, "evt-a", "100.00").texto("estado")).isEqualTo("PROCESADO");

        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName("orden anulada por pago con saldo en proceso: queda sin aplicar, no hay segundo pago")
    void anuladaConPagoEnProceso() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        pagarConSaldo();

        assertThat(avisar(referencia, "evt-p", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isEqualTo(1);
        assertThat(sinAplicar("PAGO_EN_PROCESO")).isEqualTo(1);
    }

    @Test
    @DisplayName("orden anulada y cuota ya pagada con saldo: queda sin aplicar, no se acredita dos veces")
    void anuladaYPagada() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        UUID pago = pagarConSaldo();
        confirmar.procesar(new AporteAplicado(UUID.randomUUID(), UUID.randomUUID(), pago, obligacion));
        assertThat(estadoDeLaCuota()).isEqualTo("PAGADO");

        assertThat(avisar(referencia, "evt-g", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isEqualTo(1);
        assertThat(sinAplicar("CUOTA_CERRADA")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "dos QR de la misma cuota pagados (el viejo anulado y el nuevo): uno se acredita y el otro queda sin aplicar")
    void losDosQr() {
        String vieja = pedir(UUID.randomUUID()).texto("referencia");
        cambiar("monto_condonado = 40.00");
        String nueva = pedir(UUID.randomUUID()).texto("referencia");

        assertThat(avisar(nueva, "evt-n", "60.00").texto("estado")).isEqualTo("PROCESADO");
        assertThat(avisar(vieja, "evt-o", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isEqualTo(1);
        assertThat(sinAplicar("CUOTA_CERRADA")).isEqualTo(1);
    }

    @Test
    @DisplayName("orden anulada de una cuota anulada: queda sin aplicar")
    void cuotaAnulada() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        cambiar("estado = 'ANULADO'");

        assertThat(avisar(referencia, "evt-c", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isZero();
        assertThat(sinAplicar("CUOTA_CERRADA")).isEqualTo(1);
    }
}
