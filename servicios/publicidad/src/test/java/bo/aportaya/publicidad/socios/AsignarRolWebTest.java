package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.AsignarRolAVinculo;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** E7 · el contrato HTTP de asignar un rol a una persona vinculada sin el, y quien no puede. Datos SINTETICOS. */
@PruebaWeb(SociosController.class)
class AsignarRolWebTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AsignarRolAVinculo asignarRol;

    @Test
    @DisplayName(
            "asignar rol: 200 para el operador; otro negocio 404; versión vieja 409; sin sesión 401; un participante 403; sin versión 400")
    void asignar() throws Exception {
        when(asignarRol.asignar(
                        eq(KypDelSocioWebTest.SOCIO),
                        eq(KypDelSocioWebTest.REP),
                        any(),
                        eq(0),
                        anyString(),
                        any(),
                        eq(true)))
                .thenReturn(UsuariosDelSocioWebTest.usuario("ADMIN", "ACTIVO"))
                .thenThrow(ErrorDeSocio.noEncontrado())
                .thenThrow(ErrorDeSocio.versionVieja("AP-CU145-12"));
        var operador = Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES");
        mvc.perform(pedido("{\"rol\":\"ADMIN\",\"version\":0}").with(operador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ADMIN"));
        mvc.perform(pedido("{\"rol\":\"ADMIN\",\"version\":0}").with(operador)).andExpect(status().isNotFound());
        mvc.perform(pedido("{\"rol\":\"ADMIN\",\"version\":0}").with(operador))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU145-12"));
        mvc.perform(pedido("{\"rol\":\"ADMIN\"}").with(operador)).andExpect(status().isBadRequest());
        mvc.perform(post("/socios/" + KypDelSocioWebTest.SOCIO + "/usuarios/" + KypDelSocioWebTest.REP + "/rol")
                        .header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mvc.perform(pedido("{\"rol\":\"ADMIN\",\"version\":0}").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
    }

    private static MockHttpServletRequestBuilder pedido(String cuerpo) {
        return post("/socios/" + KypDelSocioWebTest.SOCIO + "/usuarios/" + KypDelSocioWebTest.REP + "/rol")
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }
}
