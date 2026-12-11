package bo.aportaya.plataforma.web.errores;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/**
 * F1.L4.M20 · un {@code ConflictoDeEstado} (el recurso ya esta en un estado que no admite la operacion) sale como
 * {@code 409} con su {@code AP-CU<NN>-<nn>} y su detalle; la regla de negocio de siempre sigue siendo {@code 422}.
 */
@PruebaWeb(ControladorDeEnsayo.class)
class ConflictoDeEstadoWebTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("409: un conflicto de estado sale con su codigo y su detalle, no como 422 ni como 500")
    void conflictoDeEstado() throws Exception {
        mvc.perform(get("/ensayo/conflicto-de-estado").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU21-08"))
                .andExpect(jsonPath("$.detalle.estado").value("APROBADA"))
                .andExpect(jsonPath("$.trazaId").exists());
    }

    @Test
    @DisplayName("422: la regla de negocio comun sigue siendo 422 (el 409 no la arrastra)")
    void reglaDeNegocioSigueSiendo422() throws Exception {
        mvc.perform(get("/ensayo/regla-de-negocio").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU21-03"));
    }
}
