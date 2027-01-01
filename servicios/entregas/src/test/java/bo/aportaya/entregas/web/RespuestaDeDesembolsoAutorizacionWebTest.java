package bo.aportaya.entregas.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code POST /desembolsos/{id}/respuesta} (retirada, 410): antes de llegar al 410 la ruta exige
 * {@code ENTREGA_EJECUTAR}. Quien no lo tiene no distingue una orden propia de una ajena: 403, y sin sesion 401.
 */
@PruebaWeb(DesembolsosController.class)
class RespuestaDeDesembolsoAutorizacionWebTest {

    private static final UUID ORDEN = UUID.fromString("b1000000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas estadoDeLasFirmas;

    @MockitoBean
    private CU28EmitirDesembolso cu28;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU28AnularOrden anulacion;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenvio;

    @MockitoBean
    private bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta medidaDeCuenta;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarDesembolsos consultas;

    @Test
    @DisplayName("orden ajena: quien no tiene ENTREGA_EJECUTAR (participante, rol sin permisos) recibe 403 y no se"
            + " llega ni al 410; sin sesion, 401")
    void ordenAjenaSinPermisoRechazada() throws Exception {
        var cuerpo = "{\"iniciado\":\"2026-03-15T14:30:00Z\",\"exitoso\":true,\"referenciaProveedor\":\"X-1\"}";
        mvc.perform(post("/desembolsos/{id}/respuesta", ORDEN)
                        .with(Sesiones.como("PARTICIPANTE", "GRUPOS_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/desembolsos/{id}/respuesta", ORDEN)
                        .with(Sesiones.sinPermisos())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/desembolsos/{id}/respuesta", ORDEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu28);
    }
}
