package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes;
import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes.Estado;
import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes.Vigente;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Matriz de autorizacion de las rutas de anulacion (R-GAR-32): las cinco exigen {@code INCUMPLIMIENTO_RESOLVER}. El caso
 * de uso es un doble; las reglas de las dos personas se prueban contra la base en {@code CU25AnulacionTest}.
 */
@PruebaWeb(IncumplimientosController.class)
class AnulacionDeExpedienteWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b3000000-0000-4000-8000-000000000001");
    private static final UUID PROPUESTA = UUID.fromString("b3000000-0000-4000-8000-000000000002");
    private static final String DECISION = "{\"propuestaId\":\"" + PROPUESTA + "\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnulacionDeExpedientes anulacion;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AvisarDeNuevo avisarDeNuevo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes misExpedientes;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno declarador;

    @MockitoBean
    private ApelacionDelDescargo apelacionDelDescargo;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private ConsultarExpediente consultarExpediente;

    private static List<MockHttpServletRequestBuilder> rutas() {
        return List.of(
                get("/incumplimientos/anulaciones"),
                get("/incumplimientos/{id}/anulacion", EXPEDIENTE),
                cuerpo("/incumplimientos/{id}/anulacion/propuesta", "{\"motivo\":\"Cuota equivocada\"}"),
                cuerpo("/incumplimientos/{id}/anulacion/confirmacion", DECISION),
                cuerpo("/incumplimientos/{id}/anulacion/rechazo", DECISION));
    }

    private static MockHttpServletRequestBuilder cuerpo(String ruta, String json) {
        return post(ruta, EXPEDIENTE).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static RequestPostProcessor cumplimiento() {
        return Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER");
    }

    @Test
    @DisplayName("Sin token 401 y sin el permiso 403, en las cinco rutas")
    void sinPermiso() throws Exception {
        for (var peticion : rutas()) {
            mvc.perform(peticion).andExpect(status().isUnauthorized());
        }
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE"),
                Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"),
                Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS", "COBRANZA_GESTIONAR"),
                Sesiones.sinPermisos())) {
            for (var peticion : rutas()) {
                mvc.perform(peticion.with(sesion)).andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(anulacion);
    }

    @Test
    @DisplayName("Cumplimiento propone, confirma y rechaza; la respuesta no dice quien propuso")
    void conPermiso() throws Exception {
        var estado = new Estado(
                EXPEDIENTE,
                false,
                null,
                new Vigente(PROPUESTA, "Cuota equivocada", OffsetDateTime.parse("2026-12-27T10:00:00Z"), true));
        when(anulacion.proponer(eq(EXPEDIENTE), eq("Cuota equivocada"), any())).thenReturn(estado);
        when(anulacion.confirmar(eq(EXPEDIENTE), eq(PROPUESTA), any(), any()))
                .thenReturn(new Estado(EXPEDIENTE, true, null, null));
        when(anulacion.rechazar(eq(EXPEDIENTE), eq(PROPUESTA), any())).thenReturn(estado);
        when(anulacion.consultar(eq(EXPEDIENTE), any(), any())).thenReturn(estado);
        when(anulacion.pendientes(eq(1), eq(25), any(), any()))
                .thenReturn(new AnulacionDeExpedientes.Pagina(List.of(), 0));

        mvc.perform(rutas().get(0).with(cumplimiento()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(rutas().get(1).with(cumplimiento()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propuesta.esMia").value(true))
                .andExpect(jsonPath("$.propuesta.propuestaPor").doesNotExist());
        mvc.perform(rutas().get(2).with(cumplimiento())).andExpect(status().isOk());
        mvc.perform(rutas().get(3).with(cumplimiento()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anulado").value(true));
        mvc.perform(rutas().get(4).with(cumplimiento())).andExpect(status().isOk());
        verify(anulacion).confirmar(eq(EXPEDIENTE), eq(PROPUESTA), isNull(), any());

        mvc.perform(cuerpo(
                                "/incumplimientos/{id}/anulacion/confirmacion",
                                "{\"propuestaId\":\"" + PROPUESTA + "\",\"evidenciaMfa\":\"firma\"}")
                        .with(cumplimiento()))
                .andExpect(status().isOk());
        verify(anulacion).confirmar(eq(EXPEDIENTE), eq(PROPUESTA), eq("firma"), any());
    }

    @Test
    @DisplayName("rechaza · un motivo vacio o un campo de mas es 400, y un expediente ajeno o inexistente es 404")
    void entradaInvalidaYAusente() throws Exception {
        for (String json : List.of("{\"motivo\":\"   \"}", "{}", "{\"motivo\":\"x\",\"propuestaPor\":\"yo\"}")) {
            mvc.perform(cuerpo("/incumplimientos/{id}/anulacion/propuesta", json)
                            .with(cumplimiento()))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(anulacion);
        // El rechazo sigue sin aceptar evidencia: es un campo de mas.
        mvc.perform(cuerpo(
                                "/incumplimientos/{id}/anulacion/rechazo",
                                "{\"propuestaId\":\"" + PROPUESTA + "\",\"evidenciaMfa\":\"x\"}")
                        .with(cumplimiento()))
                .andExpect(status().isBadRequest());
        when(anulacion.confirmar(any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(25, 28), "Falta el segundo factor."));
        mvc.perform(rutas().get(3).with(cumplimiento()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-28"));
        reset(anulacion);
        when(anulacion.confirmar(any(), any(), any(), any()))
                .thenThrow(new ConsultarExpediente.ExpedienteNoEncontrado());
        mvc.perform(rutas().get(3).with(cumplimiento())).andExpect(status().isNotFound());
        when(anulacion.rechazar(any(), any(), any()))
                .thenThrow(new ConflictoDeEstado(CodigoError.de(25, 26), "Ya se decidio."));
        mvc.perform(rutas().get(4).with(cumplimiento()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-26"));
    }
}
