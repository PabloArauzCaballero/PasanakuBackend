package bo.aportaya.entregas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.entregas.aplicacion.ConsultarEntregas;
import bo.aportaya.entregas.aplicacion.ConsultarMiCobro;
import bo.aportaya.entregas.aplicacion.RetomarEntregaFallida;
import bo.aportaya.entregas.dominio.EntregaDetenida;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Condicion 181 · las rutas para retomar una entrega fallida (6.2.0): cada acto con su permiso. */
@PruebaWeb(EntregasController.class)
class RetomaDeEntregaWebTest {

    private static final UUID PERIODO = UUID.fromString("dddddddd-0000-4000-8000-000000000001");
    private static final String CUERPO = "{\"motivo\":\"Aportes corrigio el grupo del periodo\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RetomarEntregaFallida retomas;

    @MockitoBean
    private ConsultarMiCobro miCobro;

    @MockitoBean
    private ConsultarEntregas consultas;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    @Test
    @DisplayName("sin token: 401 en las tres")
    void sinToken() throws Exception {
        mvc.perform(get("/entregas/automaticas/detenidas")).andExpect(status().isUnauthorized());
        mvc.perform(post("/entregas/automaticas/{periodoId}/retoma", PERIODO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/entregas/automaticas/{periodoId}/retoma/confirmacion", PERIODO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(retomas);
    }

    @Test
    @DisplayName("quien confirma no pide: ENTREGA_AUTORIZAR sobre el pedido es 403")
    void autorizarNoPide() throws Exception {
        mvc.perform(post("/entregas/automaticas/{periodoId}/retoma", PERIODO)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(retomas);
    }

    @Test
    @DisplayName("quien pide no confirma: ENTREGA_EJECUTAR sobre la confirmacion es 403")
    void ejecutarNoConfirma() throws Exception {
        mvc.perform(post("/entregas/automaticas/{periodoId}/retoma/confirmacion", PERIODO)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(retomas);
    }

    @Test
    @DisplayName("un participante, o un permiso de otro modulo, no ve la lista: 403")
    void otroPermiso() throws Exception {
        mvc.perform(get("/entregas/automaticas/detenidas").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/entregas/automaticas/detenidas").with(Sesiones.como("BACKOFFICE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(retomas);
    }

    @Test
    @DisplayName("la misma persona: 403 AP-CU22-29; no fallida: 404 AP-CU22-27; en conflicto: 409 AP-CU22-28")
    void erroresDelContrato() throws Exception {
        var confirmar = post("/entregas/automaticas/{periodoId}/retoma/confirmacion", PERIODO)
                .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR"));
        doThrow(new RetomarEntregaFallida.MismaPersona()).when(retomas).confirmar(eq(PERIODO), any());
        mvc.perform(confirmar)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-29"));
        doThrow(new RetomarEntregaFallida.NoFallida()).when(retomas).confirmar(eq(PERIODO), any());
        mvc.perform(confirmar)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-27"));
        doThrow(new RetomarEntregaFallida.EnConflicto("otra")).when(retomas).confirmar(eq(PERIODO), any());
        mvc.perform(confirmar)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU22-28"));
    }

    @Test
    @DisplayName("con su permiso: la pide (PEDIDA) y la confirma (REABIERTA); un cuerpo con campos de mas se rechaza")
    void conSuPermiso() throws Exception {
        var pedir = post("/entregas/automaticas/{periodoId}/retoma", PERIODO)
                .with(Sesiones.como("BACKOFFICE", "ENTREGA_EJECUTAR"))
                .contentType(MediaType.APPLICATION_JSON);
        mvc.perform(pedir.content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PEDIDA"));
        verify(retomas).pedir(eq(PERIODO), eq("Aportes corrigio el grupo del periodo"), any());
        mvc.perform(post("/entregas/automaticas/{periodoId}/retoma/confirmacion", PERIODO)
                        .with(Sesiones.como("BACKOFFICE", "ENTREGA_AUTORIZAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("REABIERTA"));
        mvc.perform(pedir.content("{\"motivo\":\"Aportes corrigio el grupo\",\"monto\":\"1.00\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("la lista: situacion, motivo y cursor cuando la pagina viene llena; sin importes")
    void lista() throws Exception {
        var cuando = OffsetDateTime.parse("2026-12-25T10:00:00Z");
        var x = UUID.randomUUID();
        when(retomas.detenidas(isNull(), eq(1), any()))
                .thenReturn(List.of(
                        new EntregaDetenida(PERIODO, x, "FALLIDA", "AP-CU22-07", 0, cuando, cuando, null, null, null)));
        mvc.perform(get("/entregas/automaticas/detenidas?limite=1").with(Sesiones.como("BACKOFFICE", "AUDITORIA_LEER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].situacion").value("FALLIDA"))
                .andExpect(jsonPath("$.items[0].motivo").value("AP-CU22-07"))
                .andExpect(jsonPath("$.items[0].proximoIntentoEn").doesNotExist())
                .andExpect(jsonPath("$.items[0].monto").doesNotExist())
                .andExpect(jsonPath("$.proximo").value(PERIODO.toString()));
    }
}
