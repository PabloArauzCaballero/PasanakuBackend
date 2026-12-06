package bo.aportaya.publicidad.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MKT Ola 2 (CU-143 a CU-150): la matriz de acceso de {@link SociosController} mientras sus rutas son transitorias (501). Fija lo que el
 * lote L1 no puede romper al implementarlas: sin sesion 401, sin el permiso (o con el del otro lado: portal contra
 * operador, persona contra servicio) 403, y con el permiso correcto la ruta existe. El lote reemplaza cada 501 por la
 * matriz completa de su caso de uso (BOLA por socio, roles ADMIN/VENTAS/ATENCION, idempotencia, errores del contrato).
 */
@PruebaWeb(SociosController.class)
class SociosControllerWebTest {

    @Autowired
    private MockMvc mvc;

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
    @DisplayName("PORTAL_SOCIO: /socios/mios existe (501 transitorio)")
    void caso03() throws Exception {
        mvc.perform(get("/socios/mios").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNotImplemented());
    }

    @Test
    @DisplayName("BFLA: el usuario del portal no ve la bandeja de expedientes del backoffice")
    void caso04() throws Exception {
        mvc.perform(get("/socios/expedientes").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("operador con PUBLICIDAD_ANUNCIANTES: la bandeja de expedientes existe (501)")
    void caso05() throws Exception {
        mvc.perform(get("/socios/expedientes").with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotImplemented());
    }

    @Test
    @DisplayName("permiso alternativo: el operador llega a los productos del socio (501)")
    void caso06() throws Exception {
        mvc.perform(get("/socios/00000000-0000-4000-8000-0000000000aa/productos")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotImplemented());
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
    @DisplayName("consulta interna: SERVICIO_NUCLEO_FINANCIERO llega (501)")
    void caso09() throws Exception {
        mvc.perform(
                        get("/socios/interno/00000000-0000-4000-8000-0000000000aa/representantes/aaaaaaaa-0000-4000-8000-000000000001")
                                .with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isNotImplemented());
    }
}
