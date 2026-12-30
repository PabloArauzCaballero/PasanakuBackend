package bo.aportaya.transparencia.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque;
import bo.aportaya.transparencia.aplicacion.CU74EvaluarInsignias;
import bo.aportaya.transparencia.aplicacion.CU75EmitirCertificado;
import bo.aportaya.transparencia.aplicacion.CU76PublicarResena;
import bo.aportaya.transparencia.aplicacion.CU97EvaluarRiesgo;
import bo.aportaya.transparencia.aplicacion.ConsultarEtapasDePersonas;
import bo.aportaya.transparencia.aplicacion.ConsultarPuntaje;
import bo.aportaya.transparencia.aplicacion.ListarEtapas;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S2.M3 · Los permisos de {@code /reputacion} sobre operaciones que mutan algo de OTRA persona: compensar un evento,
 * revocar una insignia o un certificado, cerrar una alerta de riesgo. Sin el permiso exacto, 403/401 y el caso de uso
 * no se toca. Que el certificado sea del actor lo prueba {@code CU75RechazosTest} (el web solo ve la puerta).
 */
@PruebaWeb(ReputacionController.class)
@MockitoBean(
        types = {
            bo.aportaya.transparencia.aplicacion.ConsultarCalificacionesParaOrden.class,
            bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa.class,
            bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo.class,
            bo.aportaya.transparencia.aplicacion.ConsultarPerfilEnGrupo.class,
            ListarEtapas.class,
            ConsultarEtapasDePersonas.class
        })
class ReputacionPermisosWebTest {

    private static final UUID USUARIO = UUID.fromString("e1000000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU70RegistrarEventoReputacion cu70;

    @MockitoBean
    private CU71RecalcularPuntaje cu71;

    @MockitoBean
    private CU72SellarBloque cu72;

    @MockitoBean
    private CU74EvaluarInsignias cu74;

    @MockitoBean
    private CU75EmitirCertificado cu75;

    @MockitoBean
    private CU76PublicarResena cu76;

    @MockitoBean
    private CU97EvaluarRiesgo cu97;

    @MockitoBean
    private ConsultarPuntaje puntajes;

    @Test
    @DisplayName("CU-70 · compensar un evento de reputación exige REPUTACION_CORREGIR: un participante recibe 403")
    void compensarEsDeSoporte() throws Exception {
        mvc.perform(post("/reputacion/eventos/{id}/compensacion", USUARIO)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu70);
    }

    @Test
    @DisplayName("CU-74 · revocar la insignia de otra persona exige REPUTACION_CORREGIR: un participante recibe 403")
    void revocarInsigniaEsDeSoporte() throws Exception {
        mvc.perform(post("/reputacion/insignias/{id}/revocacion", USUARIO)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu74);
    }

    @Test
    @DisplayName("CU-75 · sin sesión con permisos no se revoca el certificado de nadie: 403")
    void revocarCertificadoSinPermiso() throws Exception {
        mvc.perform(post("/reputacion/certificados/{codigo}/revocacion", "AY-AAAA-BBBB-CCCC-DDDD")
                        .with(Sesiones.sinPermisos())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"x\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu75);
    }

    @Test
    @DisplayName("CU-71 · moderar pide RESENA_MODERAR: el cargo solo responde 403")
    void moderarSinElPermiso() throws Exception {
        mvc.perform(post("/reputacion/resenas/{id}/moderacion", USUARIO)
                        .with(Sesiones.como("MODERADOR_CONTENIDO"))
                        .header("Idempotency-Key", USUARIO.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"OCULTAR\",\"motivo\":\"prueba\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CU-97 · cerrar una alerta de riesgo es de cumplimiento, no de soporte: 403")
    void cerrarAlertaEsDeCumplimiento() throws Exception {
        mvc.perform(post("/reputacion/riesgo/alertas/{id}/cierre", USUARIO)
                        .with(Sesiones.como("SOPORTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu97);
    }

    @ParameterizedTest(name = "{0}: {1}")
    @DisplayName("con los permisos sembrados, un cargo y su equivalente llegan a lo mismo, y los demas reciben 403")
    @CsvSource({
        "SOPORTE, true, false",
        "SUPPORT_AGENT, true, false",
        "ANALISTA_CUMPLIMIENTO, false, true",
        "COMPLIANCE_ANALYST, false, true",
        "TESORERIA, false, false",
    })
    void porCargo(String cargo, boolean corrige, boolean resuelveRiesgo) throws Exception {
        // Un cuerpo vacio no pasa del contrato: 400 dice que el permiso alcanzo, 403 que no.
        for (String ruta :
                new String[] {"/reputacion/eventos/{id}/compensacion", "/reputacion/insignias/{id}/revocacion"}) {
            probar(cargo, ruta, corrige);
        }
        for (String ruta : new String[] {"/reputacion/riesgo/evaluacion", "/reputacion/riesgo/alertas/{id}/cierre"}) {
            probar(cargo, ruta, resuelveRiesgo);
        }
    }

    private void probar(String cargo, String ruta, boolean entra) throws Exception {
        mvc.perform((ruta.contains("{id}") ? post(ruta, USUARIO) : post(ruta))
                        .with(SesionDeCargo.de(cargo))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(entra ? status().isBadRequest() : status().isForbidden());
    }
}
