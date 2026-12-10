package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.cumplimiento.aplicacion.ReclamoDeLaPersona;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** H3.S7.M1 · `POST /reclamos/propios`: la persona sale del token y la matriz negativa. */
@PruebaWeb(ReclamosController.class)
class ReclamoPropioWebTest {

    private static final String CUERPO =
            "{\"categoria\":\"SERVICIO\",\"descripcion\":\"Mi calificacion tiene un error\"}";
    private static final String CLAVE = "5b0d1f2e-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarEfectoDelReclamo efecto;

    @MockitoBean
    private ConsultarBandejaDeReclamos bandeja;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private ReclamoDeLaPersona reclamoPropio;

    @Test
    @DisplayName("correcto: un participante ingresa su reclamo; el usuario sale del token, no del cuerpo")
    void correcto() throws Exception {
        UUID id = UUID.randomUUID();
        when(reclamoPropio.ingresar(eq("SERVICIO"), any(), any()))
                .thenReturn(new CU52AtenderReclamo.SalidaReclamo(
                        id,
                        "REC-2026-ab12cd34",
                        OffsetDateTime.of(2026, 3, 20, 12, 0, 0, 0, ZoneOffset.UTC),
                        5,
                        "INGRESADO"));

        mvc.perform(post("/reclamos/propios")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reclamoId").value(id.toString()))
                .andExpect(jsonPath("$.estado").value("INGRESADO"))
                .andExpect(jsonPath("$.diasHabilesPlazo").value(5));
        verify(reclamoPropio).ingresar(eq("SERVICIO"), eq("Mi calificacion tiene un error"), any());
    }

    @Test
    @DisplayName("negativa: sin token es 401; el personal de reclamos o un servicio sin rol PARTICIPANTE es 403")
    void negativa() throws Exception {
        mvc.perform(post("/reclamos/propios")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/reclamos/propios")
                        .with(Sesiones.como("SOPORTE", "RECLAMO_ATENDER", "RECLAMO_VER"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        mvc.perform(post("/reclamos/propios")
                        .with(Sesiones.como("SERVICIO_ENTREGAS", "ENTREGA_EJECUTAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reclamoPropio);
    }

    @Test
    @DisplayName("invalido: un campo de identidad en el cuerpo (usuarioId) se rechaza: nadie reclama a nombre de otro")
    void sinIdentidadEnElCuerpo() throws Exception {
        mvc.perform(post("/reclamos/propios")
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoria\":\"SERVICIO\",\"descripcion\":\"x\",\"usuarioId\":\""
                                + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(reclamoPropio);
    }
}
