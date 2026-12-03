package bo.aportaya.organizador.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.organizador.aplicacion.ConsultarEstadoDeOrganizador;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Prueba de CONTRATO del lado productor de {@code consultarEstadoDeOrganizador} (H4.S5.M3): la forma que lee
 * {@code OrganizadoresPorHttp} de publicidad y la matriz negativa (403 para el organizador, backoffice y otros
 * servicios; 401 sin token; el caso de uso no corre).
 */
@PruebaWeb(OrganizadoresController.class)
// Las dependencias de OrganizadoresController, las mismas que declara OrganizadoresControllerWebTest.
@MockitoBean(
        types = {
            bo.aportaya.organizador.aplicacion.ConsultarHabilitacion.class,
            bo.aportaya.organizador.aplicacion.CU90PostularOrganizador.class,
            bo.aportaya.organizador.aplicacion.CU91FirmarContrato.class,
            bo.aportaya.organizador.aplicacion.CU92EvaluarDesempeno.class,
            bo.aportaya.organizador.aplicacion.CU93SancionarOrganizador.class,
            bo.aportaya.organizador.aplicacion.ReclamosEnCurso.class,
            bo.aportaya.organizador.aplicacion.CU90ResolverHabilitacion.class,
            bo.aportaya.organizador.aplicacion.CU90ConsultarBandeja.class,
            bo.aportaya.organizador.aplicacion.CU90HabilitacionBasica.class
        })
class EstadoDeOrganizadoresWebTest {

    private static final UUID ORGANIZADOR = UUID.fromString("b8000000-0000-4000-8000-0000000000a1");
    private static final UUID USUARIO = UUID.fromString("b8000000-0000-4000-8000-0000000000a2");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarEstadoDeOrganizador estados;

    @Test
    @DisplayName("200: SERVICIO_PUBLICIDAD recibe id, usuario titular y estado; nada mas")
    void servicioLee() throws Exception {
        when(estados.ejecutar(eq(ORGANIZADOR), any()))
                .thenReturn(Optional.of(new ConsultarEstadoDeOrganizador.Estado(ORGANIZADOR, USUARIO, "SUSPENDIDO")));

        mvc.perform(get("/organizadores/{id}/estado", ORGANIZADOR).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizadorId").value(ORGANIZADOR.toString()))
                .andExpect(jsonPath("$.usuarioId").value(USUARIO.toString()))
                .andExpect(jsonPath("$.estado").value("SUSPENDIDO"))
                .andExpect(jsonPath("$.nivel").doesNotExist());
    }

    @Test
    @DisplayName("404: el organizador no existe")
    void inexistente() throws Exception {
        when(estados.ejecutar(eq(ORGANIZADOR), any())).thenReturn(Optional.empty());

        mvc.perform(get("/organizadores/{id}/estado", ORGANIZADOR).with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("403: el organizador, backoffice, ADMIN_PLATAFORMA y otro servicio no leen; el caso de uso no corre")
    void otrosNoLeen() throws Exception {
        for (var sesion : List.of(
                Sesiones.como("PARTICIPANTE", "GRUPO_CREAR"),
                Sesiones.como("BACKOFFICE", "PUBLICIDAD_MODERAR"),
                Sesiones.como("ADMIN_PLATAFORMA"),
                Sesiones.como("SERVICIO_GRUPOS"),
                Sesiones.sinPermisos())) {
            mvc.perform(get("/organizadores/{id}/estado", ORGANIZADOR).with(sesion))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(estados);
    }

    @Test
    @DisplayName("401: sin token; 400: id que no es UUID")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get("/organizadores/{id}/estado", ORGANIZADOR)).andExpect(status().isUnauthorized());
        mvc.perform(get("/organizadores/{id}/estado", "no-es-uuid").with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(estados);
    }
}
