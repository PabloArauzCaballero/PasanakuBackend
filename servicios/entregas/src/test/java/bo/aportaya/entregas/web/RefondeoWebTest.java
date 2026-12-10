package bo.aportaya.entregas.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** H2.S1.M8 · {@code POST /entregas/{entregaId}/refondeo}: retirado (410), con la guardia de permiso antes. */
@PruebaWeb(EntregasController.class)
class RefondeoWebTest {

    private static final UUID ENTREGA = UUID.fromString("ffffffff-0000-4000-8000-000000000001");
    private static final String CLAVE = "ffffffff-0000-4000-8000-0000000000aa";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private ConsultarEntregas consultas;

    @Test
    @DisplayName("H2.S1.M8 · sin token 401; con ENTREGA_AUTORIZAR (no ejecuta) 403; nada llega al caso de uso")
    void negativos() throws Exception {
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA).header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isForbidden());
        verifyNoInteractions(pozo);
    }

    @Test
    @DisplayName(
            "H2.S1.M8 · con ENTREGA_EJECUTAR el refondeo responde 410 AP-CU22-25: un aviso de aportes completa el fondeo")
    void refondeoRetirado() throws Exception {
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-25"));
        verifyNoInteractions(pozo);
    }
}
