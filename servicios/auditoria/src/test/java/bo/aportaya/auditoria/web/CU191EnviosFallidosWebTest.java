package bo.aportaya.auditoria.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.mensajeria.EnvioFallido;
import bo.aportaya.plataforma.mensajeria.EnviosFallidos;
import bo.aportaya.plataforma.mensajeria.PaginaDeEnviosFallidos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-191 por HTTP: la forma de la respuesta, quien la ve y que parametros se rechazan. */
@PruebaWeb(EnviosFallidosController.class)
class CU191EnviosFallidosWebTest {

    private static final String RUTA = "/envios-fallidos/auditoria";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EnviosFallidos envios;

    @Test
    @DisplayName(
            "Dado un envío que un servicio no pudo entregar a la cola · Cuando se le piden sus envíos fallidos · Entonces sale con su motivo en palabras y sin el contenido")
    void correcto() throws Exception {
        var id = UUID.fromString("a0000000-0000-4000-8000-0000000000e1");
        when(envios.pagina(null, 20))
                .thenReturn(new PaginaDeEnviosFallidos(
                        List.of(new EnvioFallido(
                                id, "auditoria.aviso", OffsetDateTime.parse("2026-12-01T10:00:00Z"), 3, "No salió.")),
                        true));

        mvc.perform(get(RUTA).with(Sesiones.como("SYSTEMS_ADMIN", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hayMas").value(true))
                .andExpect(jsonPath("$.envios[0].eventoId").value(id.toString()))
                .andExpect(jsonPath("$.envios[0].intentos").value(3))
                .andExpect(jsonPath("$.envios[0].motivo").value("No salió."))
                .andExpect(jsonPath("$.envios[0].length()").value(5));
    }

    @Test
    @DisplayName(
            "Dado alguien sin el permiso del tablero de sistemas · Cuando pide los envíos fallidos · Entonces responde 401 sin sesión y 403 con ella")
    void sinPermiso() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(envios);
    }

    @ParameterizedTest
    @ValueSource(strings = {"limite=0", "limite=101", "limite=abc", "despuesDe=no-es-un-identificador"})
    @DisplayName("Dado un parámetro fuera de su dominio · Cuando se piden los envíos fallidos · Entonces responde 400")
    void invalido(String consulta) throws Exception {
        var partes = consulta.split("=");
        when(envios.pagina(any(), anyInt())).thenReturn(new PaginaDeEnviosFallidos(List.of(), false));

        mvc.perform(get(RUTA).param(partes[0], partes[1]).with(Sesiones.como("SYSTEMS_ADMIN", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(envios);
    }
}
