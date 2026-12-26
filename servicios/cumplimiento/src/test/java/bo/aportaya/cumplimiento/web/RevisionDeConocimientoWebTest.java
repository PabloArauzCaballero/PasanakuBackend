package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.ConsultarPlazos;
import bo.aportaya.cumplimiento.aplicacion.RecursoAjeno;
import bo.aportaya.cumplimiento.aplicacion.RegistrarRevisionDeConocimiento;
import bo.aportaya.cumplimiento.aplicacion.RegistrarRevisionDeConocimiento.Registrada;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Resultado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-06 y R-UIF-25 · ver y registrar una revision de conocimiento: permiso, contrato y rechazos. */
@PruebaWeb(UifController.class)
@Import({PlazosWeb.class, RecursoAjenoHttp.class})
class RevisionDeConocimientoWebTest {

    private static final UUID ID = UUID.fromString("c9000000-0000-4000-8000-000000000267");
    private static final UUID PERSONA = UUID.fromString("c9000000-0000-4000-8000-000000000268");
    private static final String RUTA = "/uif/revisiones-de-conocimiento/" + ID;
    private static final String FUNDAMENTO = "Datos, ocupacion y movimientos sin cambios";
    private static final String CUERPO =
            """
            {"resultado": "RATIFICADA", "fundamento": "%s", "respaldo": "EXP-1"}"""
                    .formatted(FUNDAMENTO);
    private static final LocalDate HOY = LocalDate.of(2030, 6, 15);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrarRevisionDeConocimiento revisiones;

    @MockitoBean
    private ConsultarPlazos consulta;

    @MockitoBean
    private OperacionesUifWeb operaciones;

    @MockitoBean
    private TableroDeCumplimientoWeb tablero;

    @MockitoBean
    private AccionesDeCumplimientoWeb acciones;

    private static MockHttpServletRequestBuilder registra(String cuerpo) {
        return post(RUTA)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("200 al consultar, sin nombre ni documento; 201 al registrar y 200 al repetir")
    void feliz() throws Exception {
        var staff = Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_REPORTAR");
        when(revisiones.consultar(eq(ID), any()))
                .thenReturn(new RevisionDeConocimiento(ID, PERSONA, "ALTO", 6, HOY, true, Optional.empty()));
        mvc.perform(get(RUTA).with(staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$.usuarioId").value(PERSONA.toString()))
                .andExpect(jsonPath("$.nivelDeRiesgo").value("ALTO"))
                .andExpect(jsonPath("$.anteriorEl").isEmpty());

        for (boolean esNueva : new boolean[] {true, false}) {
            when(revisiones.registrar(eq(ID), eq(Resultado.RATIFICADA), eq(FUNDAMENTO), eq("EXP-1"), any()))
                    .thenReturn(new Registrada(ID, Resultado.RATIFICADA, HOY, HOY.plusMonths(6), esNueva));
            mvc.perform(registra(CUERPO).with(staff))
                    .andExpect(status().is(esNueva ? 201 : 200))
                    .andExpect(jsonPath("$.proximaEl").value("2030-12-15"));
        }
    }

    @Test
    @DisplayName("rechaza: 401 sin token y 403 sin el permiso, en las dos operaciones")
    void sinPermiso() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(registra(CUERPO)).andExpect(status().isUnauthorized());
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "PARTICIPANTE"),
                Sesiones.como("BACKOFFICE", "AUDITORIA_LEER"),
                Sesiones.como("BACKOFFICE", "DILIGENCIA_ELEVAR"),
                Sesiones.sinPermisos())) {
            mvc.perform(get(RUTA).with(sesion)).andExpect(status().isForbidden());
            mvc.perform(registra(CUERPO).with(sesion)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(revisiones);
    }

    @Test
    @DisplayName("rechaza: 400 sin fundamento, sin respaldo, con otro resultado o eligiendo quien o cuando; 404 y 422")
    void entradaInvalida() throws Exception {
        var staff = Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_REPORTAR");
        for (String malo : List.of(
                "{}",
                CUERPO.replace(FUNDAMENTO, "corto"),
                CUERPO.replace("EXP-1", ""),
                CUERPO.replace("RATIFICADA", "ELEVADA"),
                CUERPO.replace("}", ", \"proximaEl\": \"2099-01-01\"}"),
                CUERPO.replace("}", ", \"ejecutadaPor\": \"" + PERSONA + "\"}"))) {
            mvc.perform(registra(malo).with(staff)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(revisiones);

        when(revisiones.consultar(eq(ID), any())).thenThrow(new RecursoAjeno());
        mvc.perform(get(RUTA).with(staff)).andExpect(status().isNotFound());
        when(revisiones.registrar(any(), any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(6, 3), "No podes revisar tu propia cuenta."));
        mvc.perform(registra(CUERPO).with(staff))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU06-03"));
    }
}
