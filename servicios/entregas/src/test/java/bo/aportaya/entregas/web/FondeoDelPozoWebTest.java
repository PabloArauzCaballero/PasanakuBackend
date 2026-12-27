package bo.aportaya.entregas.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** El contrato HTTP de {@code POST /entregas/pozo-completo}. */
@PruebaWeb(EntregasController.class)
class FondeoDelPozoWebTest {

    private static final UUID ENTREGA = UUID.fromString("a7000000-0000-4000-8000-000000000001");
    private static final UUID FONDEO = UUID.fromString("a7000000-0000-4000-8000-000000000002");
    private static final String CLAVE = "a7000000-0000-4000-8000-0000000000ff";

    private static final String CUERPO =
            """
            {"grupoId":"a7000000-0000-4000-8000-000000000011","periodoId":"a7000000-0000-4000-8000-000000000012",
             "turnoId":"a7000000-0000-4000-8000-000000000013","cupoId":"a7000000-0000-4000-8000-000000000014",
             "beneficiarioId":"a7000000-0000-4000-8000-000000000015","metodoDesembolso":"TRANSFERENCIA_BANCARIA",
             "fechaProgramada":"2026-10-20"}
            """;

    @Autowired
    private MockMvc mvc;

    // EJEC10: las lecturas de entregas tienen su propia prueba (LecturaDeEntregasWebTest).

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEntregas consultasDeEntregas;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @Test
    @DisplayName(
            "D35 · 410 AP-CU22-24 aunque el pedido sea valido (nuevo o repetido): el pozo lo mide la saga y el caso de uso no se invoca")
    void retirado() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/entregas/pozo-completo")
                            .with(Sesiones.como("OPERADOR", "ENTREGA_EJECUTAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU22-24"));
        }
        verifyNoInteractions(pozo);
    }

    @Test
    @DisplayName(
            "403 sin el permiso, 401 sin sesion, 400 sin clave o con EFECTIVO_ORGANIZADOR; el caso de uso no se invoca")
    void guardiaYValidacion() throws Exception {
        mvc.perform(post("/entregas/pozo-completo")
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        mvc.perform(post("/entregas/pozo-completo")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/entregas/pozo-completo")
                        .with(Sesiones.como("OPERADOR", "ENTREGA_EJECUTAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/entregas/pozo-completo")
                        .with(Sesiones.como("OPERADOR", "ENTREGA_EJECUTAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("TRANSFERENCIA_BANCARIA", "EFECTIVO_ORGANIZADOR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(pozo);
    }

    @Test
    @DisplayName("D35 · el pedido con ACH_INTERBANCARIA (el metodo nuevo) tambien es 410, no 400")
    void metodoNuevoRetirado() throws Exception {
        mvc.perform(post("/entregas/pozo-completo")
                        .with(Sesiones.como("OPERADOR", "ENTREGA_EJECUTAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("TRANSFERENCIA_BANCARIA", "ACH_INTERBANCARIA")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-24"));
        verifyNoInteractions(pozo);
    }
}
