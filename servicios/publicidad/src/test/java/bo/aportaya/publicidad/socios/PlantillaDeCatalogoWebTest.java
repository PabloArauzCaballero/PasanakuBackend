package bo.aportaya.publicidad.socios;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.web.SociosController;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** H2.S2.M1 · {@code descargarPlantillaDeCatalogo}: CSV y XLSX, portal u operador; sin sesion 401; formato malo 400. */
@PruebaWeb(SociosController.class)
class PlantillaDeCatalogoWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("plantilla CSV desde el portal: 200 con los encabezados del contrato")
    void csv() throws Exception {
        mvc.perform(get("/socios/plantilla-de-catalogo?formato=CSV").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", Matchers.startsWith("text/csv")))
                .andExpect(content().string(Matchers.containsString("titulo,texto,precio")));
    }

    @Test
    @DisplayName("plantilla XLSX para el operador: 200 con el tipo de hoja de cálculo")
    void xlsx() throws Exception {
        mvc.perform(get("/socios/plantilla-de-catalogo?formato=XLSX")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", Matchers.startsWith("application/vnd.openxmlformats")));
    }

    @Test
    @DisplayName("plantilla sin sesión 401, sin permiso 403 y con un formato desconocido 400")
    void negativos() throws Exception {
        mvc.perform(get("/socios/plantilla-de-catalogo?formato=CSV")).andExpect(status().isUnauthorized());
        mvc.perform(get("/socios/plantilla-de-catalogo?formato=CSV").with(Sesiones.como("PARTICIPANTE", "GRUPOS_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/plantilla-de-catalogo?formato=PDF").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
    }
}
