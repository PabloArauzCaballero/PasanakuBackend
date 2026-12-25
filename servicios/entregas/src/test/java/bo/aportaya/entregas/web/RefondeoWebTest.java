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

/** R4-17 · {@code POST /entregas/{entregaId}/refondeo}: permiso propio, clave obligatoria y el 422 del contrato. */
@PruebaWeb(EntregasController.class)
class RefondeoWebTest {

    private static final UUID ENTREGA = UUID.fromString("ffffffff-0000-4000-8000-000000000001");
    private static final String CLAVE = "ffffffff-0000-4000-8000-0000000000aa";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private ConsultarEntregas consultas;

    @Test
    @DisplayName("R4-17 · sin token 401; con ENTREGA_AUTORIZAR (no ejecuta) 403; sin Idempotency-Key 400; nada llega")
    void negativos() throws Exception {
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA).header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isForbidden());
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA).with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(pozo);
    }

    @Test
    @DisplayName("D35 · con ENTREGA_EJECUTAR responde 410 AP-CU22-25: el refondeo lo hace el barrido de la saga")
    void retirado() throws Exception {
        mvc.perform(post("/entregas/{id}/refondeo", ENTREGA)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-25"));
        verifyNoInteractions(pozo);
    }
}
