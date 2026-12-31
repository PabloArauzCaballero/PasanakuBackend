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

    private void cambiar(String sentencia) {
        dslFixtura.execute(sentencia, obligacion);
    }

    @Test
    @DisplayName(
            "Dado una orden vencida de una cuota que se sigue debiendo · Cuando llega dos veces el aviso firmado · Entonces se acredita una sola vez")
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
    @DisplayName(
            "Dado una orden anulada y la cuota todavia debida por ese importe o mas · Cuando llega el aviso firmado · Entonces hoy se acredita")
    void anuladaYDebida() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        cambiar("UPDATE aportes.obligacion_aporte SET monto_recargo = 5.00 WHERE id = ?");

        assertThat(avisar(referencia, "evt-a", "100.00").texto("estado")).isEqualTo("PROCESADO");

        assertThat(pagos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una orden anulada por un pago con saldo en proceso · Cuando llega el aviso firmado · Entonces queda sin aplicar y no hay un segundo pago")
    void anuladaConPagoEnProceso() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        pagarConSaldo();

        assertThat(avisar(referencia, "evt-p", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isEqualTo(1);
        assertThat(sinAplicar("PAGO_EN_PROCESO")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una orden anulada de una cuota ya pagada con saldo · Cuando llega el aviso firmado · Entonces queda sin aplicar y no se acredita dos veces")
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
            "Dado dos QR de la misma cuota, el viejo anulado y el nuevo · Cuando se pagan los dos · Entonces uno se acredita y el otro queda sin aplicar")
    void losDosQr() {
        String vieja = pedir(UUID.randomUUID()).texto("referencia");
        cambiar("UPDATE aportes.obligacion_aporte SET monto_condonado = 40.00 WHERE id = ?");
        String nueva = pedir(UUID.randomUUID()).texto("referencia");

        assertThat(avisar(nueva, "evt-n", "60.00").texto("estado")).isEqualTo("PROCESADO");
        assertThat(avisar(vieja, "evt-o", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isEqualTo(1);
        assertThat(sinAplicar("CUOTA_CERRADA")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una orden anulada de una cuota anulada · Cuando llega el aviso firmado · Entonces queda sin aplicar")
    void cuotaAnulada() {
        String referencia = pedir(UUID.randomUUID()).texto("referencia");
        cambiar("UPDATE aportes.obligacion_aporte SET estado = 'ANULADO' WHERE id = ?");

        assertThat(avisar(referencia, "evt-c", "100.00").texto("estado")).isEqualTo("SIN_APLICAR");

        assertThat(pagos()).isZero();
        assertThat(sinAplicar("CUOTA_CERRADA")).isEqualTo(1);
    }
}
