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

/**
 * H1.S1.M2 (BOLA) · programar, aprobar y anotar la ejecucion de una tarea son de UN grupo. La capa web fija que el guardia
 * corre ANTES del caso de uso: el actor de otro grupo recibe 404 (igual que una tarea inexistente, D4), {@code grupos} sin
 * responder es 503 reintentable, y en ambos casos el caso de uso NUNCA se invoca. Que el guardia decida bien contra la base
 * lo prueba {@code CUAdministradorDelGrupoTest}.
 */
@PruebaWeb(AutomatizacionController.class)
class AdministracionDelGrupoWebTest {

    private static final UUID TAREA = UUID.fromString("b9100000-0000-4000-8000-000000000001");
    private static final UUID REGLA = UUID.fromString("b9100000-0000-4000-8000-000000000002");
    private static final UUID GRUPO = UUID.fromString("b9100000-0000-4000-8000-000000000003");

    private static final String PROGRAMAR =
            "{\"reglaId\":\"" + REGLA + "\",\"grupoId\":\"" + GRUPO + "\",\"programadaPara\":\"2027-01-05T10:00:00Z\"}";
    private static final String EJECUCION =
            "{\"iniciada\":\"2026-12-10T10:00:00Z\",\"resultado\":\"EXITO\",\"registrosAfectados\":3,\"detalleJson\":\"{}\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private CU95DefinirAutomatizacion cu95;

    @MockitoBean
    private CU96EjecutarTarea cu96;

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder como(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder pedido) {
        return pedido.with(Sesiones.como("ORGANIZADOR")).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    @DisplayName("404 al aprobar la tarea de otro grupo: AP-CU96-07 y el caso de uso no corre")
    void aprobarTareaAjena() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(como(post("/automatizacion/tareas/{id}/aprobacion", TAREA)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-07"));

        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName("404 al anotar la ejecucion de la tarea de otro grupo: AP-CU96-07 y el caso de uso no corre")
    void anotarEjecucionAjena() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(como(post("/automatizacion/tareas/{id}/ejecuciones", TAREA)).content(EJECUCION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-07"));

        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName("404 al programar una tarea en un grupo que quien llama no administra")
    void programarEnGrupoAjeno() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDelGrupo(eq(GRUPO), any());

        mvc.perform(como(post("/automatizacion/tareas")).content(PROGRAMAR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-07"));

        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName("503 reintentable si grupos no responde: AP-CU96-08, nada cambia y el caso de uso no corre")
    void gruposNoResponde() throws Exception {
        doThrow(new ServicioNoDisponible(CodigoError.de(96, 8), "No pudimos confirmar quien administra el grupo.", 5))
                .when(administrador)
                .exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(como(post("/automatizacion/tareas/{id}/aprobacion", TAREA)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.codigo").value("AP-CU96-08"));

        verifyNoInteractions(cu96);
    }
}
