package bo.aportaya.plataforma.pruebas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.mensajeria.EnviosFallidos;
import bo.aportaya.plataforma.mensajeria.PaginaDeEnviosFallidos;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** CU-191 por HTTP: la matriz que comparten los controladores de envios fallidos de todos los servicios. */
public abstract class MatrizDeEnviosFallidos {

    private final String ruta;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EnviosFallidos envios;

    protected MatrizDeEnviosFallidos(String servicio) {
        this.ruta = "/envios-fallidos/" + servicio;
    }

    @BeforeEach
    void paginaVacia() {
        org.mockito.Mockito.reset(envios);
        when(envios.pagina(any(), anyInt())).thenReturn(new PaginaDeEnviosFallidos(List.of(), false));
    }

    @Test
    @DisplayName("con el permiso del tablero de sistemas responde la pagina")
    void correcto() throws Exception {
        mvc.perform(get(ruta).with(Sesiones.como("SYSTEMS_ADMIN", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hayMas").value(false))
                .andExpect(jsonPath("$.envios").isEmpty());
    }

    @Test
    @DisplayName("sin sesion 401 y con otro permiso 403: no se consulta nada")
    void sinPermiso() throws Exception {
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(envios);
    }

    @ParameterizedTest
    @CsvSource({"limite,0", "limite,101", "limite,abc", "despuesDe,no-es-un-identificador"})
    @DisplayName("un parametro fuera de su dominio es 400 y no se consulta nada")
    void invalido(String parametro, String valor) throws Exception {
        mvc.perform(get(ruta).param(parametro, valor).with(Sesiones.como("SYSTEMS_ADMIN", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(envios);
    }
}
