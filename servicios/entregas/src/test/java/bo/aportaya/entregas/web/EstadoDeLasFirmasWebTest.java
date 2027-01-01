package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.ConsultarDesembolsos;
import bo.aportaya.entregas.aplicacion.ConsultarEstadoDeLasFirmas;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** R10-16 · {@code GET /desembolsos/estado-de-las-firmas}: matriz de permisos y la forma del estado honesto. */
@PruebaWeb(DesembolsosController.class)
class EstadoDeLasFirmasWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarEstadoDeLasFirmas firmas;

    @MockitoBean
    private CU28EmitirDesembolso cu28;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.CU28AnularOrden anulacion;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ReenviarEntregaRechazada reenvio;

    @MockitoBean
    private ConsultarDesembolsos consultas;

    @MockitoBean
    private bo.aportaya.entregas.dominio.puertos.MedidaDeCuenta medidaDeCuenta;

    @Test
    @DisplayName("R10-16 · sin token 401; un participante 403; nada se consulta")
    void negativos() throws Exception {
        mvc.perform(get("/desembolsos/estado-de-las-firmas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/desembolsos/estado-de-las-firmas").with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(firmas);
    }

    @Test
    @DisplayName(
            "R10-16 · Auditoria lee el estado: corte, convivencia, evidencia v2, entregas sin titular y sin verificador")
    void estado() throws Exception {
        when(firmas.ver(any()))
                .thenReturn(new ConsultarEstadoDeLasFirmas.Estado(
                        OffsetDateTime.parse("2026-12-15T00:00:00Z"), true, "STEP_UP_V2", 3, false));
        mvc.perform(get("/desembolsos/estado-de-las-firmas").with(Sesiones.como("AUDITOR", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.convivenciaVigente").value(true))
                .andExpect(jsonPath("$.evidenciaExigida").value("STEP_UP_V2"))
                .andExpect(jsonPath("$.entregasSinTitularConfirmado").value(3))
                .andExpect(jsonPath("$.verificadorDeCuentas").value(false))
                .andExpect(jsonPath("$.stepUpExigidoDesde").exists());
    }
}
