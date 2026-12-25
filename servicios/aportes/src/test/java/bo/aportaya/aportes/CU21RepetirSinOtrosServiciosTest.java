package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-21 por HTTP con {@code svc_aportes}: repetir un pago propio no depende de que otro servicio este de pie. */
class CU21RepetirSinOtrosServiciosTest extends BaseDePagoConSaldoPorHttp {

    private final UUID clave = UUID.randomUUID();

    private void todoCaido() {
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.empty());
        clearInvocations(grupos);
        respuestas.clear();
        pedidos.clear();
    }

    @Test
    @DisplayName(
            "Dada una cuota ya pagada con saldo · Cuando la persona repite el pago con grupos y nucleo caídos · Entonces recibe el mismo pago y no se cobra otra vez")
    void mismoPagoConTodoCaido() {
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(clave));
        todoCaido();

        var enProceso = pagar(clave);
        debitado(pago, obligacion);
        var pagada = pagar(clave);

        assertThat(enProceso.estado()).as(enProceso.json().toString()).isEqualTo(200);
        assertThat(enProceso.json().path("pagoId").asText()).isEqualTo(pago.toString());
        assertThat(enProceso.json().path("estadoPago").asText()).isEqualTo("EN_PROCESO");
        assertThat(pagada.estado()).isEqualTo(200);
        assertThat(pagada.json().path("pagoId").asText()).isEqualTo(pago.toString());
        assertThat(pagada.json().path("estadoObligacion").asText()).isEqualTo("PAGADO");
        assertThat(quedo()).isEqualTo("1 pagos, PAGADO");
        assertThat(pedidos).isEmpty();
        verifyNoInteractions(grupos);
    }

    @Test
    @DisplayName("rechaza con grupos caido una clave nueva: AP-CU21-07 y no se cobra nada")
    void claveNuevaConGruposCaido() {
        tiene("100.00", "BOB");
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.empty());

        assertThat(pagar(clave).codigo()).isEqualTo("AP-CU21-07");
        assertThat(quedo()).isEqualTo("0 pagos, PENDIENTE");
    }

    @Test
    @DisplayName("rechaza a otra persona que repite una clave ajena: decide grupos (AP-CU21-06) y no ve el pago")
    void claveDeOtraPersona() {
        tiene("100.00", "BOB");
        UUID pago = pagoDe(pagar(clave));
        persona = fixtura.usuario();
        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(false, true)));

        var ajena = pagar(clave);
        assertThat(ajena.codigo()).isEqualTo("AP-CU21-06");
        assertThat(ajena.json().toString()).doesNotContain(pago.toString());

        when(grupos.admisibilidad(any(), any())).thenReturn(Optional.empty());
        assertThat(pagar(clave).codigo()).as("sin respuesta de grupos tampoco").isEqualTo("AP-CU21-07");
        assertThat(quedo()).startsWith("1 pagos");
    }
}
