package bo.aportaya.organizador.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
 * H1.S1.M9 (BOLA, regla 90.1.3) · un ORGANIZADOR sobre la tarea de un grupo que no administra recibe 404 (igual que una
 * tarea inexistente) y el caso de uso NO corre; con grupos sin responder, 503 y tampoco corre. Matriz negativa de
 * {@code programarTarea}, {@code aprobarTarea} y {@code anotarEjecucion}.
 */
@PruebaWeb(AutomatizacionController.class)
class TareaAjenaWebTest {

    private static final UUID TAREA = UUID.fromString("c9000000-0000-4000-8000-0000000000a2");
    private static final UUID GRUPO = UUID.fromString("c9000000-0000-4000-8000-000000000002");
    private static final String PROGRAMAR =
            """
            {"reglaId":"c9000000-0000-4000-8000-000000000009","grupoId":"c9000000-0000-4000-8000-000000000002",
             "programadaPara":"2026-03-15T06:00:00Z"}
            """;
    private static final String EJECUCION =
            """
            {"iniciada":"2026-03-15T06:00:00Z","resultado":"EXITO","registrosAfectados":1,"detalleJson":"{}"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administrador;

    @MockitoBean
    private CU96EjecutarTarea cu96;

    @MockitoBean
    private CU95DefinirAutomatizacion cu95;

    @Test
    @DisplayName("404 · aprobar y anotar la ejecucion de la tarea de otro grupo: el caso de uso no corre")
    void aprobarYAnotarTareaAjena() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(post("/automatizacion/tareas/{id}/aprobacion", TAREA).with(Sesiones.como("ORGANIZADOR")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-05"));
        mvc.perform(post("/automatizacion/tareas/{id}/ejecuciones", TAREA)
                        .with(Sesiones.como("ORGANIZADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EJECUCION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-05"));
        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName("404 · programar una tarea en un grupo que no administra: el caso de uso no corre")
    void programarEnGrupoAjeno() throws Exception {
        doThrow(new NoEsDelGrupo()).when(administrador).exigirDelGrupo(eq(GRUPO), any());

        mvc.perform(post("/automatizacion/tareas")
                        .with(Sesiones.como("ORGANIZADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PROGRAMAR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-05"));
        verifyNoInteractions(cu96);
    }

    @Test
    @DisplayName("503 · grupos no responde: falla cerrado, nada cambia y el caso de uso no corre")
    void gruposCaido() throws Exception {
        doThrow(new ServicioNoDisponible(CodigoError.de(96, 6), "No pudimos confirmar.", 5))
                .when(administrador)
                .exigirDeLaTarea(eq(TAREA), any());

        mvc.perform(post("/automatizacion/tareas/{id}/aprobacion", TAREA).with(Sesiones.como("ORGANIZADOR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU96-06"));
        verifyNoInteractions(cu96);
    }
}
