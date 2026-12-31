package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.CasoDeOrigen;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** CU-19 · R-BIL-58: el pedido de reembolso que dice de que caso viene. */
@PruebaWeb(PagosController.class)
class PagosReembolsoConOrigenWebTest {

    private static final UUID PAGO = UUID.fromString("ffffffff-0000-4000-8000-000000000001");
    private static final UUID REEMBOLSO = UUID.fromString("ffffffff-0000-4000-8000-000000000002");
    private static final UUID RECLAMO = UUID.fromString("ffffffff-0000-4000-8000-000000000003");
    private static final String CLAVE = "ffffffff-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    // Sistemas › Proveedores y Webhooks: comparte controlador.
    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99ActivarProveedor activarProveedor;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos consultarPlataforma;

    @MockitoBean
    private CU19ReembolsarPago cu19;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19AprobarReembolso aprobacion;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar cu173;

    @MockitoBean
    private CU99EnrutarProveedor cu99;

    @MockitoBean
    private CU100RecibirWebhookPasarela cu100;

    @Test
    @DisplayName("R-BIL-58 · el caso de origen se comprueba antes de pedir; a medias o de otra clase es 400")
    void conCasoDeOrigen() throws Exception {
        when(cu19.esPagoDelSolicitante(any(), any())).thenReturn(true);
        when(cu19.solicitar(any(), any()))
                .thenReturn(
                        new CU19ReembolsarPago.SalidaSolicitud(REEMBOLSO, "SOLICITADO", Dinero.de("0.00", Moneda.BOB)));
        var caso = new CasoDeOrigen.Origen("RECLAMO", RECLAMO);

        pedirCon("{\"clase\":\"RECLAMO\",\"id\":\"" + RECLAMO + "\"}").andExpect(status().isCreated());

        var orden = inOrder(cu19);
        orden.verify(cu19).exigirCasoPropio(eq(caso), any());
        orden.verify(cu19).solicitar(argThat(e -> caso.equals(e.origen())), any());
        clearInvocations(cu19);

        pedirCon("{\"clase\":\"RECLAMO\"}").andExpect(status().isBadRequest());
        pedirCon("{\"id\":\"" + RECLAMO + "\"}").andExpect(status().isBadRequest());
        pedirCon("{\"clase\":\"COMPRA\",\"id\":\"" + RECLAMO + "\"}").andExpect(status().isBadRequest());
        verifyNoInteractions(cu19);
    }

    private ResultActions pedirCon(String origen) throws Exception {
        return mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"monto\":{\"monto\":\"350.00\",\"moneda\":\"BOB\"},\"motivo\":\"DUPLICADO\",\"origen\":"
                        + origen + "}"));
    }
}
