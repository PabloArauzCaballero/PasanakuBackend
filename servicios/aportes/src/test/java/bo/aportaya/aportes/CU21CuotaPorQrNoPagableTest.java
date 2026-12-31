package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-21 · repetir el pedido de un QR cuando la cuota ya no se puede pagar: no vuelve ningun QR vivo. */
class CU21CuotaPorQrNoPagableTest extends BaseDeCuotaPorQr {

    @Autowired
    private CU21PagarConSaldo conSaldo;

    private void pagarConSaldo() {
        var ctx = ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        conSaldo.pagarConSaldo(UUID.randomUUID().toString(), obligacion, Optional.empty(), true, ctx);
    }

    private void rechaza(UUID clave, String codigo) {
        Http r = pedir(clave);
        exigir(r, 422);
        assertThat(r.texto("codigo")).isEqualTo(codigo);
        assertThat(r.json().path("contenidoQr").isMissingNode()).isTrue();
    }

    @Test
    @DisplayName(
            "Dado una orden emitida y un pago con saldo en proceso · Cuando se repite el pedido · Entonces AP-CU21-18")
    void conPagoEnProceso() {
        UUID clave = UUID.randomUUID();
        exigir(pedir(clave), 201);
        pagarConSaldo();

        rechaza(clave, "AP-CU21-18");
        rechaza(UUID.randomUUID(), "AP-CU21-18");
    }

    @Test
    @DisplayName("Dado una orden emitida y el periodo ya cerrado · Cuando se repite el pedido · Entonces AP-CU21-04")
    void conPeriodoCerrado() {
        UUID clave = UUID.randomUUID();
        exigir(pedir(clave), 201);
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, false)));

        rechaza(clave, "AP-CU21-04");
        rechaza(UUID.randomUUID(), "AP-CU21-04");
    }

    @Test
    @DisplayName(
            "Dado una orden emitida y la cuota anulada con el mismo pendiente · Cuando se repite · Entonces AP-CU21-01")
    void conCuotaAnulada() {
        UUID clave = UUID.randomUUID();
        exigir(pedir(clave), 201);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET estado = 'ANULADO' WHERE id = ?", obligacion);

        rechaza(clave, "AP-CU21-01");
        rechaza(UUID.randomUUID(), "AP-CU21-01");
    }
}
