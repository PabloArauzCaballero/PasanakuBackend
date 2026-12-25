package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU147ProductosDelSocio;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MKT Ola 2 (CU-143 a CU-150): la matriz de ACCESO de {@link SociosController} (sin sesion 401, sin el permiso o con
 * el del otro lado —portal contra operador, persona contra servicio— 403, y con el permiso correcto la ruta responde).
 * Desde el lote L1 ninguna ruta es transitoria: con el permiso correcto responden 200 (los 501 desaparecieron). La
 * matriz completa de cada caso de uso (BOLA, roles, errores del contrato) esta en {@code socios/*WebTest}.
 */
@PruebaWeb(SociosController.class)
class SociosControllerWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU145UsuariosDelSocio cu145;

    @MockitoBean
    private CU147ProductosDelSocio cu147;

    @Test
    @DisplayName("sin sesion: /socios/mios responde 401")
    void caso01() throws Exception {
        mvc.perform(get("/socios/mios")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("participante sin PORTAL_SOCIO: 403")
    void caso02() throws Exception {
        mvc.perform(get("/socios/mios").with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PORTAL_SOCIO: /socios/mios responde 200 (ya no es transitoria)")
    void caso03() throws Exception {
        when(cu145.misSocios(any())).thenReturn(List.of());
        mvc.perform(get("/socios/mios").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("BFLA: el usuario del portal no ve la bandeja de expedientes del backoffice")
    void caso04() throws Exception {
        mvc.perform(get("/socios/expedientes").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("participante sin PUBLICIDAD_ANUNCIANTES: la bandeja de expedientes responde 403")
    void caso05() throws Exception {
        mvc.perform(get("/socios/expedientes").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("permiso alternativo: el operador llega a los productos del socio (200)")
    void caso06() throws Exception {
        when(cu147.listar(any(), any(), any(), any(), any(), eq(true)))
                .thenReturn(new CU147ProductosDelSocio.Pagina(List.of(), Optional.empty()));
        mvc.perform(get("/socios/00000000-0000-4000-8000-0000000000aa/productos")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("BFLA: el operador no entra al perfil del portal (solo PORTAL_SOCIO)")
    void caso07() throws Exception {
        mvc.perform(get("/socios/00000000-0000-4000-8000-0000000000aa/perfil")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("consulta interna: una persona con PORTAL_SOCIO recibe 403")
    void caso08() throws Exception {
        mvc.perform(
                        get("/socios/interno/00000000-0000-4000-8000-0000000000aa/representantes/aaaaaaaa-0000-4000-8000-000000000001")
                                .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("consulta interna: SERVICIO_NUCLEO_FINANCIERO llega (200)")
    void caso09() throws Exception {
        when(cu145.representacion(any(), any(), any()))
                .thenReturn(new CU145UsuariosDelSocio.Representacion(
                        java.util.UUID.fromString("00000000-0000-4000-8000-0000000000aa"),
                        java.util.UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001"),
                        "ADMIN",
                        java.util.Set.of(),
                        true,
                        java.util.List.of(),
                        "ACTIVO",
                        false));
        mvc.perform(
                        get("/socios/interno/00000000-0000-4000-8000-0000000000aa/representantes/aaaaaaaa-0000-4000-8000-000000000001")
                                .with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isOk());
    }
}
