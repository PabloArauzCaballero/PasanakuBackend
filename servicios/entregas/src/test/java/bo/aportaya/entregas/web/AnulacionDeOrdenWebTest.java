package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.ActoDeOperador;
import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.ConsultarDesembolsos;
import bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas;
import bo.aportaya.plataforma.dominio.CodigoError;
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

/** R10-18 · {@code POST /desembolsos/{ordenId}/anulacion}: permisos, codigos del contrato y forma de la salida. */
@PruebaWeb(DesembolsosController.class)
class AnulacionDeOrdenWebTest {

    private static final UUID ORDEN = UUID.fromString("b1800000-0000-4000-8000-000000000001");
    private static final UUID ENTREGA = UUID.fromString("b1800000-0000-4000-8000-000000000002");
    private static final String CUERPO = "{\"motivo\":\"La cuenta destino dejo de estar verificada\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU28AnularOrden anulacion;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenvio;

    @MockitoBean
    private CU28EmitirDesembolso cu28;

    @MockitoBean
    private ConsultarDesembolsos consultas;

    @MockitoBean
    private ConsultarEstadoDeLasFirmas firmas;

    @MockitoBean
    private bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta medidaDeCuenta;

    private ResultActions anular(String cuerpo, String rol, String... permisos) throws Exception {
        return mvc.perform(post("/desembolsos/" + ORDEN + "/anulacion")
                .with(Sesiones.como(rol, permisos))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("rechaza · R10-18: sin token 401, sin ENTREGA_EJECUTAR 403, y el caso de uso no se llama")
    void sinPermiso() throws Exception {
        mvc.perform(post("/desembolsos/" + ORDEN + "/anulacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        anular(CUERPO, "PARTICIPANTE", "BILLETERA_OPERAR").andExpect(status().isForbidden());
        verifyNoInteractions(anulacion);
    }

    @Test
    @DisplayName("rechaza · R10-18: cuerpo sin motivo o con campos no declarados es 400")
    void cuerpoInvalido() throws Exception {
        anular("{}", "BACKOFFICE", "ENTREGA_EJECUTAR").andExpect(status().isBadRequest());
        anular(
                        "{\"motivo\":\"La cuenta dejo de estar apta\",\"estado\":\"ACREDITADA\"}",
                        "BACKOFFICE",
                        "ENTREGA_EJECUTAR")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(anulacion);
    }

    @Test
    @DisplayName("R10-18 · 200 con la orden CANCELADA y la entrega que quedo libre")
    void anula() throws Exception {
        when(anulacion.anular(eq(ORDEN), any(), any(), any()))
                .thenReturn(new CU28AnularOrden.Salida(ORDEN, ENTREGA, "CANCELADA", true));
        anular(CUERPO, "BACKOFFICE", "ENTREGA_EJECUTAR")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordenId").value(ORDEN.toString()))
                .andExpect(jsonPath("$.entregaId").value(ENTREGA.toString()))
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.esNueva").value(true));
    }

    @Test
    @DisplayName("R10-23 · 202 con ANULACION_PENDIENTE mientras el proveedor no confirma; 409 AP-CU28-21 si la rechaza")
    void pendiente() throws Exception {
        when(anulacion.anular(eq(ORDEN), any(), any(), any()))
                .thenReturn(new CU28AnularOrden.Salida(ORDEN, ENTREGA, "ANULACION_PENDIENTE", true))
                .thenThrow(new CU28AnularOrden.NoAnulable(CodigoError.de(28, 21), "el proveedor no cancelo"));
        anular(CUERPO, "BACKOFFICE", "ENTREGA_EJECUTAR")
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("ANULACION_PENDIENTE"));
        anular(CUERPO, "BACKOFFICE", "ENTREGA_EJECUTAR")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU28-21"));
    }

    @Test
    @DisplayName("rechaza · R10-18: sesion no operador 403 AP-CU28-14 · no existe 404 AP-CU28-05 · no RETENIDA 409"
            + " AP-CU28-15 · pago informado 409 AP-CU28-16")
    void codigos() throws Exception {
        when(anulacion.anular(eq(ORDEN), any(), any(), any()))
                .thenThrow(new ActoDeOperador.SoloOperador(CodigoError.de(28, 14)))
                .thenThrow(new CU28AnularOrden.OrdenNoEncontrada(ORDEN))
                .thenThrow(new CU28AnularOrden.NoAnulable(CodigoError.de(28, 15), "no retenida"))
                .thenThrow(new CU28AnularOrden.NoAnulable(CodigoError.de(28, 16), "pago informado"));
        anular(CUERPO, "PARTICIPANTE", "ENTREGA_EJECUTAR")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU28-14"));
        anular(CUERPO, "BACKOFFICE", "ENTREGA_EJECUTAR")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU28-05"));
        anular(CUERPO, "BACKOFFICE", "ENTREGA_EJECUTAR")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU28-15"));
        anular(CUERPO, "BACKOFFICE", "ENTREGA_EJECUTAR")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU28-16"));
    }
}
