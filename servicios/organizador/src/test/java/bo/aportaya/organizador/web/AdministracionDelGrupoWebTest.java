package bo.aportaya.organizador.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo;
import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo.NoEsDelGrupo;
import bo.aportaya.organizador.aplicacion.CU95DefinirAutomatizacion;
import bo.aportaya.organizador.aplicacion.CU96EjecutarTarea;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * H1.S2.M3 (BOLA) · programar, aprobar y anotar la ejecucion de una tarea son de UN grupo. La capa web fija que el guardia
 * corre ANTES del caso de uso: el organizador de otro grupo recibe 404 (la misma respuesta que una tarea inexistente, D4),
 * {@code grupos} sin responder es 503 reintentable, y en ambos casos el caso de uso NUNCA se invoca. Que el guardia
 * decida bien contra la base lo prueba {@code CUAdministradorDelGrupoTest}.
 */
@PruebaWeb(AutomatizacionController.class)
class AdministracionDelGrupoWebTest {

    private static final UUID REGLA = UUID.fromString("b9100000-0000-4000-8000-000000000001");
    private static final UUID TAREA = UUID.fromString("b9100000-0000-4000-8000-000000000002");
    private static final UUID GRUPO = UUID.fromString("b9100000-0000-4000-8000-000000000003");

    private static final String PROGRAMAR =
            "{\"reglaId\":\"" + REGLA + "\",\"grupoId\":\"" + GRUPO + "\",\"programadaPara\":\"2030-01-01T10:00:00Z\"}";
    private static final String EJECUCION =
            "{\"iniciada\":\"2030-01-01T10:00:00Z\",\"resultado\":\"EXITO\",\"registrosAfectados\":1,\"detalleJson\":\"{}\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private CU95DefinirAutomatizacion cu95;

    @MockitoBean
    private CU96EjecutarTarea cu96;

    private static MockHttpServletRequestBuilder como(MockHttpServletRequestBuilder pedido) {
        return pedido.with(Sesiones.como("PARTICIPANTE", "GRUPO_ADMINISTRAR")).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    @DisplayName("404 al programar la tarea de un grupo que no administra: el caso de uso no corre")
    void programarAjeno() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDelGrupo(eq(GRUPO), any());

        mvc.perform(como(post("/automatizacion/tareas")).content(PROGRAMAR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-05"));
        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName(
            "404 al aprobar la tarea de otro grupo: el mismo cuerpo que una inexistente, y el caso de uso no corre")
    void aprobarAjena() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(como(post("/automatizacion/tareas/{id}/aprobacion", TAREA)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-05"));
        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName("404 al anotar la ejecucion de la tarea de otro grupo: el caso de uso no corre")
    void anotarAjena() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(como(post("/automatizacion/tareas/{id}/ejecuciones", TAREA)).content(EJECUCION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-05"));
        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName(
            "503 reintentable si grupos no responde: no es un 404 que parezca definitivo, y el caso de uso no corre")
    void gruposNoResponde() throws Exception {
        doThrow(new ServicioNoDisponible(CodigoError.de(96, 6), "No pudimos confirmar quien administra el grupo.", 5))
                .when(administrador)
                .exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(como(post("/automatizacion/tareas/{id}/aprobacion", TAREA)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.codigo").value("AP-CU96-06"));
        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName(
            "H2.S1.M6 · 403: un participante sin GRUPO_ADMINISTRAR (ya no existe el rol ORGANIZADOR) no programa, aprueba ni anota")
    void sinPermisoDeAdministrar() throws Exception {
        var sinPermiso = Sesiones.como("PARTICIPANTE", "BILLETERA_VER");

        mvc.perform(post("/automatizacion/tareas")
                        .with(sinPermiso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROGRAMAR))
                .andExpect(status().isForbidden());
        mvc.perform(post("/automatizacion/tareas/{id}/aprobacion", TAREA).with(sinPermiso))
                .andExpect(status().isForbidden());
        mvc.perform(post("/automatizacion/tareas/{id}/ejecuciones", TAREA)
                        .with(sinPermiso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EJECUCION))
                .andExpect(status().isForbidden());
        verifyNoInteractions(administrador, cu96);
    }
}
