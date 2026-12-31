package bo.aportaya.conversaciones;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.web.EnviosFallidosController;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.web.EnviosFallidosDePrueba;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** CU-191 · Con su rol real este servicio lee su outbox y no el ajeno. */
class EnviosFallidosRepositorioTest {

    @Test
    @DisplayName("svc_conversaciones lee sus envios fallidos y la base le niega los de otro servicio")
    void suOutboxSiElAjenoNo() throws Exception {
        var fuente = ComoElServicio.conRol("svc_conversaciones");
        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                        new EnviosFallidosController(EnviosFallidosDePrueba.sobre("conversaciones", fuente)))
                .build();

        mvc.perform(get("/envios-fallidos/conversaciones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.envios").isArray());

        var ajeno = EnviosFallidosDePrueba.sobre("aportes", fuente);
        assertThatThrownBy(() -> ajeno.pagina(null, 1))
                .isInstanceOfSatisfying(
                        DataAccessException.class, e -> org.assertj.core.api.Assertions.assertThat(e.sqlState())
                                .isEqualTo("42501"));
    }
}
