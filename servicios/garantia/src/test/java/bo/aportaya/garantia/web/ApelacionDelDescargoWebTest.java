package bo.aportaya.garantia.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H3.S6.M2 · Contrato HTTP de la apelacion del descargo y matriz de autorizacion negativa (regla 80.2.3): quien apela
 * es un participante; quien resuelve exige {@code INCUMPLIMIENTO_RESOLVER} (el organizador, otro operador, el
 * participante, sin permisos y sin token reciben 403/401), y el error de cuatro ojos llega como 422 con su codigo.
 * Los casos de uso van mockeados: lo que se prueba aca es la capa web; la persistencia esta en {@code CU25ApelacionTest}.
 */
@PruebaWeb(IncumplimientosController.class)
class ApelacionDelDescargoWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b3000000-0000-4000-8000-000000000011");
    private static final UUID APELACION = UUID.fromString("b3000000-0000-4000-8000-000000000012");
    private static final String APELAR = "{\"argumento\":\"El banco demoro el abono\"}";
    private static final String RESOLVER = "{\"aceptada\":false,\"resolucion\":\"Sin prueba nueva\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AvisarDeNuevo avisarDeNuevo;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes misExpedientes;

    @MockitoBean
    private ApelacionDelDescargo apelacion;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private CU25DeclararIncumplimiento cu25;

    @MockitoBean
    private bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno declarador;

    @MockitoBean
    private CU27RestringirDeudor cu27;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private ConsultarExpediente consultarExpediente;

    private ResultActions apelarCon(RequestPostProcessor sesion) throws Exception {
        var peticion = post("/incumplimientos/{id}/descargo/apelacion", EXPEDIENTE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(APELAR);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    private ResultActions resolverCon(RequestPostProcessor sesion) throws Exception {
        var peticion = post("/incumplimientos/{id}/descargo/apelacion/resolucion", EXPEDIENTE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(RESOLVER);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    @Test
    @DisplayName("correcto · el participante apela: 201 y el argumento llega entero al caso de uso")
    void participanteApela() throws Exception {
        when(apelacion.apelar(any(), any()))
                .thenReturn(new ApelacionDelDescargo.SalidaApelacion(APELACION, "PRESENTADA", true));

        apelarCon(Sesiones.como("PARTICIPANTE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.apelacionId").value(APELACION.toString()))
                .andExpect(jsonPath("$.esNueva").value(true));

        var capturada = ArgumentCaptor.forClass(ApelacionDelDescargo.EntradaApelacion.class);
        verify(apelacion).apelar(capturada.capture(), any());
        assertThat(capturada.getValue().expedienteId()).isEqualTo(EXPEDIENTE);
        assertThat(capturada.getValue().argumento()).isEqualTo("El banco demoro el abono");
    }

    @Test
    @DisplayName("limite · repetir la apelacion responde 200 con la misma")
    void repetirDevuelve200() throws Exception {
        when(apelacion.apelar(any(), any()))
                .thenReturn(new ApelacionDelDescargo.SalidaApelacion(APELACION, "PRESENTADA", false));

        apelarCon(Sesiones.como("PARTICIPANTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esNueva").value(false));
    }

    @Test
    @DisplayName("negativo · 401 sin token y 403 sin rol de participante al apelar")
    void apelarSinSesion() throws Exception {
        apelarCon(null).andExpect(status().isUnauthorized());
        apelarCon(Sesiones.sinPermisos()).andExpect(status().isForbidden());
        verifyNoInteractions(apelacion);
    }

    @Test
    @DisplayName("negativo · BOLA: apelar un expediente ajeno responde 404 AP-CU25-02, igual que uno inexistente (D4)")
    void apelarExpedienteAjenoEs404() throws Exception {
        when(apelacion.apelar(any(), any())).thenThrow(new ConsultarExpediente.ExpedienteNoEncontrado());

        mvc.perform(post("/incumplimientos/{id}/descargo/apelacion", UUID.randomUUID())
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(APELAR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-02"));
    }

    @Test
    @DisplayName("correcto · cumplimiento (INCUMPLIMIENTO_RESOLVER) resuelve y la decision llega al caso de uso")
    void cumplimientoResuelve() throws Exception {
        when(apelacion.resolver(any(), any()))
                .thenReturn(new ApelacionDelDescargo.SalidaResolucionDeApelacion(
                        APELACION, "RECHAZADA", "EN_GESTION_COBRANZA"));

        resolverCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.estadoDelExpediente").value("EN_GESTION_COBRANZA"));

        var capturada = ArgumentCaptor.forClass(ApelacionDelDescargo.EntradaResolucionDeApelacion.class);
        verify(apelacion).resolver(capturada.capture(), any());
        assertThat(capturada.getValue().aceptada()).isFalse();
        assertThat(capturada.getValue().resolucion()).isEqualTo("Sin prueba nueva");
    }

    @Test
    @DisplayName("negativo · 403: organizador, otro operador y participante no resuelven apelaciones")
    void otrosNoResuelven() throws Exception {
        resolverCon(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).andExpect(status().isForbidden());
        resolverCon(Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS", "COBRANZA_GESTIONAR"))
                .andExpect(status().isForbidden());
        resolverCon(Sesiones.como("PARTICIPANTE")).andExpect(status().isForbidden());
        resolverCon(Sesiones.sinPermisos()).andExpect(status().isForbidden());
        verifyNoInteractions(apelacion);
    }

    @Test
    @DisplayName("negativo · 401 sin token al resolver")
    void resolverSinToken() throws Exception {
        resolverCon(null).andExpect(status().isUnauthorized());
        verifyNoInteractions(apelacion);
    }

    @Test
    @DisplayName("invalido · cuatro ojos: el mismo resolutor llega como 422 con su codigo AP-CU25-09")
    void mismoResolutorEs422() throws Exception {
        when(apelacion.resolver(any(), any()))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(25, 9), "La apelacion la resuelve otra persona: quien resolvio el descargo..."));

        resolverCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU25-09"));
    }
}
