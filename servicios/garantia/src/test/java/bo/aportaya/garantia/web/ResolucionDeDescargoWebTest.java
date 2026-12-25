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
 * P-12 (decision de Pablo, 2026-12-02) · CU-25 {@code resolverDescargo}: el descargo lo resuelve CUMPLIMIENTO desde el
 * backoffice con {@code INCUMPLIMIENTO_RESOLVER}; el organizador no.
 *
 * <p>Antes el endpoint pedia {@code GRUPO_ADMINISTRAR}: el organizador pasaba la guardia pero la RLS no le dejaba ver
 * el expediente («no existe»), y el operador que si lo ve no tenia el permiso. Nadie podia resolver. Esta es la matriz
 * de autorizacion del endpoint (regla 80.2.3): el permitido, el organizador, otro operador, sin permisos y sin token.
 */
@PruebaWeb(IncumplimientosController.class)
class ResolucionDeDescargoWebTest {

    private static final UUID EXPEDIENTE = UUID.fromString("b2000000-0000-4000-8000-000000000011");
    private static final UUID DESCARGO = UUID.fromString("b2000000-0000-4000-8000-000000000012");
    private static final String CUERPO = "{\"aceptado\":false,\"resolucion\":\"El comprobante no coincide\"}";

    @Autowired
    private MockMvc mvc;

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

    private ResultActions resolverCon(RequestPostProcessor sesion) throws Exception {
        var peticion = post("/incumplimientos/{id}/descargo/resolucion", EXPEDIENTE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(CUERPO);
        return mvc.perform(sesion == null ? peticion : peticion.with(sesion));
    }

    @Test
    @DisplayName("P-12 · cumplimiento (INCUMPLIMIENTO_RESOLVER) resuelve y la decision llega entera al caso de uso")
    void cumplimientoResuelve() throws Exception {
        when(cu25.resolverDescargo(any(), any()))
                .thenReturn(
                        new CU25DeclararIncumplimiento.SalidaResolucion(DESCARGO, "RECHAZADO", "EN_GESTION_COBRANZA"));

        resolverCon(Sesiones.como("BACKOFFICE", "INCUMPLIMIENTO_RESOLVER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.descargoId").value(DESCARGO.toString()))
                .andExpect(jsonPath("$.estadoDelDescargo").value("RECHAZADO"))
                .andExpect(jsonPath("$.estadoDelExpediente").value("EN_GESTION_COBRANZA"));

        var capturada = ArgumentCaptor.forClass(CU25DeclararIncumplimiento.EntradaResolucion.class);
        verify(cu25).resolverDescargo(capturada.capture(), any());
        assertThat(capturada.getValue().expedienteId()).isEqualTo(EXPEDIENTE);
        assertThat(capturada.getValue().aceptado()).isFalse();
        assertThat(capturada.getValue().resolucion()).isEqualTo("El comprobante no coincide");
    }

    @Test
    @DisplayName("rechaza P-12 · 403: el organizador (GRUPO_ADMINISTRAR) ya no resuelve descargos")
    void elOrganizadorNoResuelve() throws Exception {
        resolverCon(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")).andExpect(status().isForbidden());
        verifyNoInteractions(cu25);
    }

    @Test
    @DisplayName("rechaza P-12 · 403: un operador de backoffice sin INCUMPLIMIENTO_RESOLVER no resuelve")
    void otroOperadorNoResuelve() throws Exception {
        // La sesion de operador es privilegiada en la RLS (ve el expediente): lo unico que lo frena es el permiso.
        resolverCon(Sesiones.como("BACKOFFICE", "CUMPLIMIENTO_CASOS", "RECLAMO_ATENDER", "COBRANZA_GESTIONAR"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu25);
    }

    @Test
    @DisplayName("rechaza P-12 · 403: el participante imputado no resuelve su propio descargo")
    void elParticipanteNoResuelve() throws Exception {
        resolverCon(Sesiones.como("PARTICIPANTE")).andExpect(status().isForbidden());
        verifyNoInteractions(cu25);
    }

    @Test
    @DisplayName("rechaza P-12 · 403: un rol que el catalogo no tiene, sin permisos, no resuelve")
    void sinPermisosNoResuelve() throws Exception {
        resolverCon(Sesiones.sinPermisos()).andExpect(status().isForbidden());
        verifyNoInteractions(cu25);
    }

    @Test
    @DisplayName("rechaza P-12 · 401: sin token no se resuelve nada")
    void sinTokenNoResuelve() throws Exception {
        resolverCon(null).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu25);
    }
}
