package bo.aportaya.conversaciones.chat;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU158Denuncias;
import bo.aportaya.conversaciones.web.ConversacionesController;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-158 · el criterio del permiso de moderar se prueba en la guardia HTTP (corre en webTest y en integrationTest). */
@PruebaWeb(ConversacionesController.class)
class CU158PermisoDeModerarWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU158Denuncias cu158;

    @Test
    @DisplayName(
            "Dado un operador sin permiso de moderar conversaciones · Cuando pide las denuncias · Entonces recibe 403")
    void sinPermiso() throws Exception {
        mvc.perform(get("/conversaciones/denuncias").with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/conversaciones/denuncias").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/conversaciones/denuncias/" + UUID.randomUUID() + "/resolucion")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"PROCEDENTE\",\"motivo\":\"x\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu158);
    }
}
