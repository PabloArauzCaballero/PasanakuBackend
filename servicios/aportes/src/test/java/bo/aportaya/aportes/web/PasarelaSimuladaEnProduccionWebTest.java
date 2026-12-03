package bo.aportaya.aportes.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * EJEC-18 · los botones de la pasarela SIMULADA no existen en produccion, observado por HTTP: con el perfil
 * {@code production} el {@link PasarelaSimuladaController} no se registra y las CINCO rutas {@code /qr/simulador/**}
 * responden 404 aun con una sesion que tiene todos los permisos que piden (no es un 401/403 que delate la ruta).
 * {@code PasarelaSimuladaPerfilTest} prueba lo mismo a nivel de bean; este lo prueba en la respuesta.
 */
@PruebaWeb(PasarelaSimuladaController.class)
@ActiveProfiles("production")
class PasarelaSimuladaEnProduccionWebTest {

    private static final String PAGO = "00000000-0000-4000-8000-0000000000c1";
    private static final String GRUPO = "00000000-0000-4000-8000-0000000000c4";

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("invalido · en production las 5 rutas del simulador responden 404, aun con todos los permisos")
    void noExistenEnProduccion() throws Exception {
        var todos = Sesiones.como("ADMIN_PLATAFORMA", "ADMIN_PLATAFORMA", "BILLETERA_VER", "BILLETERA_OPERAR");
        mvc.perform(get("/qr/simulador/pagos/" + PAGO).with(todos)).andExpect(status().isNotFound());
        mvc.perform(post("/qr/simulador/pagos/" + PAGO + "/aviso").with(todos)).andExpect(status().isNotFound());
        mvc.perform(get("/qr/simulador/grupos/" + GRUPO + "/pagos").with(todos)).andExpect(status().isNotFound());
        mvc.perform(post("/qr/simulador/grupos/" + GRUPO + "/avisos-de-pago")
                        .with(todos)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodoId\":\"" + PAGO + "\",\"alcance\":\"TODOS\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/qr/simulador/avisos-de-pago")
                        .with(todos)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }
}
