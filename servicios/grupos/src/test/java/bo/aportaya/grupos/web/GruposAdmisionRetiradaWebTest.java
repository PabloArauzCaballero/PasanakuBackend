package bo.aportaya.grupos.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S1.M8 (supuesto a confirmar con Pablo): la admision humana se ELIMINO. Las tres operaciones con las que una persona decidia
 * una solicitud (decision directa del organizador, propuesta del administrador y resolucion de backoffice) y la puerta heredada
 * «aceptar por enlace» responden 410 sin invocar ningun caso de uso; la guardia de permiso sigue antes del 410. La admision la
 * hace el sistema al canjear una invitacion valida (ver {@code CanjeAdmiteWebTest}).
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@MockitoBean(types = bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class)
class GruposAdmisionRetiradaWebTest {

    private static final UUID SOLICITUD = UUID.fromString("c6a00000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CanjearInvitacion canjearInvitacion;

    @MockitoBean
    private CU20CrearGrupo cu20;

    @MockitoBean
    private CU59CalcularPlazo cu59;

    @MockitoBean
    private CU64TraspasarCupo cu64;

    @MockitoBean
    private CU65Retirarse cu65;

    @MockitoBean
    private CU68Postular cu68;

    @MockitoBean
    private CU68AceptarIngreso cu68Decision;

    @MockitoBean
    private InvitacionesWeb invitaciones;

    @MockitoBean
    private AdmisionDelGrupo admision;

    @MockitoBean
    private CU69Invitar cu69;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @MockitoBean
    private RespuestasAOtrosServicios respuestas;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    private org.springframework.test.web.servlet.ResultActions decidir(String decision) throws Exception {
        return mvc.perform(post("/grupos/solicitudes/{id}/decision", SOLICITUD)
                .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"" + decision + "\",\"motivo\":\"no corresponde\"}"));
    }

    @Test
    @DisplayName(
            "410 AP-CU68-17 · la decision directa del organizador (aceptar o rechazar) no existe y no invoca el caso de uso")
    void laDecisionDirectaSeRetira() throws Exception {
        decidir("ACEPTAR")
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU68-17"));
        decidir("RECHAZAR")
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU68-17"));
        // Backoffice (la alternativa de permiso) tampoco decide, y sin cuerpo tambien es 410, no 415 ni 400.
        mvc.perform(post("/grupos/solicitudes/{id}/decision", SOLICITUD)
                        .with(Sesiones.como("BACKOFFICE", "ADMIN_PLATAFORMA"))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU68-17"));

        verifyNoInteractions(cu68Decision, afuera);
    }

    @Test
    @DisplayName(
            "410 AP-CU68-18 y AP-CU68-19 · ni el administrador propone ni backoffice resuelve: no hay expediente humano")
    void proponerYResolverSeRetiran() throws Exception {
        mvc.perform(
                        post("/grupos/solicitudes/{id}/propuestas", SOLICITUD)
                                .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"decision\":\"ACEPTAR\",\"motivo\":\"conozco a la persona\",\"revisionEsperada\":0}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU68-18"));
        mvc.perform(post("/grupos/solicitudes/{id}/resoluciones", SOLICITUD)
                        .with(Sesiones.como("BACKOFFICE", "ADMIN_PLATAFORMA"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\",\"motivo\":\"ok\",\"revisionEsperada\":1}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU68-19"));

        verifyNoInteractions(cu68Decision, admision);
    }

    @Test
    @DisplayName("410 AP-CU69-20 · aceptar por enlace (la puerta heredada que creaba al participante ACTIVO) no existe")
    void aceptarPorEnlaceSeRetira() throws Exception {
        mvc.perform(post("/grupos/invitaciones/enlace/aceptar")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tokenId\":\"" + UUID.randomUUID() + "\",\"token\":\"" + "a".repeat(64)
                                + "\",\"hashReglamento\":\"" + "b".repeat(64) + "\",\"aceptaReglamento\":true}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU69-20"));
        verifyNoInteractions(invitaciones, cu68Decision);
    }

    @Test
    @DisplayName("sin permiso sigue siendo 403 y sin sesion 401: el retiro no abre nada")
    void laGuardiaSigueIgual() throws Exception {
        mvc.perform(post("/grupos/solicitudes/{id}/decision", SOLICITUD)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/grupos/solicitudes/{id}/decision", SOLICITUD)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/grupos/solicitudes/{id}/propuestas", SOLICITUD)
                        .with(Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/grupos/solicitudes/{id}/resoluciones", SOLICITUD)
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"ACEPTAR\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu68Decision, admision);
    }
}
