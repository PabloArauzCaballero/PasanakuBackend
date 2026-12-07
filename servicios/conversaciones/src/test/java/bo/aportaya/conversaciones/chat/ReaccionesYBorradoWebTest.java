package bo.aportaya.conversaciones.chat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU154Reaccionar;
import bo.aportaya.conversaciones.aplicacion.chat.CU157BorrarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.web.ConversacionesController;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-154 y CU-157 por HTTP (separado de MensajesWebTest por el tope de 300 lineas del barrido): reacciones y borrado
 * con la matriz negativa. Los casos de uso son dobles; la base la prueban CU154ReaccionarTest y CU157BorrarMensajeTest.
 */
@PruebaWeb(ConversacionesController.class)
class ReaccionesYBorradoWebTest {

    static final UUID C = UUID.fromString("c1540000-0000-4000-8000-0000000000c1");
    static final UUID M = UUID.fromString("c1540000-0000-4000-8000-0000000000d1");
    static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU154Reaccionar cu154;

    @MockitoBean
    private CU157BorrarMensaje cu157;

    @Test
    @DisplayName("reacciones: 200 con la vigente, 400 fuera de la lista, 409 AP-CU154-01/02, 404 ajena, 204 al quitar")
    void reacciones() throws Exception {
        String ruta = "/conversaciones/" + C + "/mensajes/" + M + "/reaccion";
        when(cu154.reaccionar(eq(C), eq(M), eq("GRACIAS"), any()))
                .thenReturn(new Vistas.VistaMensaje(
                        M,
                        C,
                        7,
                        9,
                        null,
                        Lado.SOCIO,
                        false,
                        "TEXTO",
                        "hola",
                        null,
                        null,
                        null,
                        null,
                        "VISIBLE",
                        null,
                        null,
                        List.of(new Vistas.VistaReaccion("GRACIAS", 1, true)),
                        EN,
                        false))
                .thenThrow(ErroresDelChat.noReaccionable())
                .thenThrow(ErroresDelChat.bloqueadaParaReaccionar())
                .thenThrow(ErroresDelChat.noEncontrado());
        var pedido = put(ruta)
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reaccion\":\"GRACIAS\"}");
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacciones[0].reaccion").value("GRACIAS"))
                .andExpect(jsonPath("$.reacciones[0].mia").value(true))
                .andExpect(jsonPath("$.idCliente").doesNotExist());
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU154-01"));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU154-02"));
        mvc.perform(pedido).andExpect(status().isNotFound());
        mvc.perform(put(ruta)
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reaccion\":\"ME_ENOJA\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete(ruta).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNoContent());
        mvc.perform(delete(ruta)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("borrar: 204; 409 AP-CU157-01 y AP-CU157-03; 422 AP-CU157-02; 404 ajena; 400 con un alcance invalido")
    void borrar() throws Exception {
        String ruta = "/conversaciones/" + C + "/mensajes/" + M + "/borrado";
        doNothing()
                .doThrow(ErroresDelChat.fueraDeLaVentana())
                .doThrow(ErroresDelChat.enRevision())
                .doThrow(ErroresDelChat.soloElAutor())
                .doThrow(ErroresDelChat.noEncontrado())
                .when(cu157)
                .borrar(eq(C), eq(M), eq("PARA_TODOS"), any());
        var pedido = post(ruta)
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"alcance\":\"PARA_TODOS\"}");
        mvc.perform(pedido).andExpect(status().isNoContent());
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU157-01"));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU157-03"));
        mvc.perform(pedido)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU157-02"));
        mvc.perform(pedido).andExpect(status().isNotFound());
        mvc.perform(post(ruta)
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alcance\":\"PARA_EL_OTRO\"}"))
                .andExpect(status().isBadRequest());
        doThrow(new IllegalStateException("no deberia llegar")).when(cu157).borrar(any(), any(), eq("PARA_MI"), any());
        mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content("{\"alcance\":\"PARA_MI\"}"))
                .andExpect(status().isUnauthorized());
    }
}
