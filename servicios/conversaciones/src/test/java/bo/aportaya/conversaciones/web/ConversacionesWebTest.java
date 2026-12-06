package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU151IniciarConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.CU156BloqueoYPreferencias;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.dominio.chat.Silencio;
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
 * CU-151 por HTTP: 201 la primera vez y 200 la segunda, el lado y el nombre de quien pregunta, la carpeta que no viaja
 * al cliente, y la matriz negativa (401, 403, 404, 422, 503, 400 por cursor). El caso de uso es un doble: lo que pasa
 * en la base lo prueba CU151IniciarConversacionTest. Datos SINTETICOS.
 */
@PruebaWeb(ConversacionesController.class)
class ConversacionesWebTest {

    static final UUID SOCIO = UUID.fromString("c1510000-0000-4000-8000-0000000000a1");
    static final UUID CONVERSACION = UUID.fromString("c1510000-0000-4000-8000-0000000000b1");
    static final OffsetDateTime CREADA = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU151IniciarConversacion cu151;

    @MockitoBean
    private CU156BloqueoYPreferencias cu156;

    static Vistas.VistaConversacion vista(boolean creada) {
        return new Vistas.VistaConversacion(
                CONVERSACION,
                SOCIO,
                "Panaderia Sintetica",
                null,
                "Cliente",
                null,
                Lado.CLIENTE,
                "ACTIVA",
                false,
                false,
                new Vistas.VistaPreferencias(Silencio.NINGUNO, null, false),
                null,
                0,
                0,
                0,
                null,
                null,
                CREADA,
                creada);
    }

    private String cuerpo() {
        return "{\"socioId\":\"" + SOCIO + "\"}";
    }

    @Test
    @DisplayName("201 la primera vez y 200 la segunda, con la misma conversacion")
    void creadaYRecuperada() throws Exception {
        when(cu151.iniciar(eq(SOCIO), any(), any())).thenReturn(vista(true)).thenReturn(vista(false));
        var pedido = post("/conversaciones")
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo());

        mvc.perform(pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conversacionId").value(CONVERSACION.toString()))
                .andExpect(jsonPath("$.miLado").value("CLIENTE"))
                .andExpect(jsonPath("$.nombreCliente").value("Cliente"))
                .andExpect(jsonPath("$.silencio.silencio").value("NINGUNO"))
                .andExpect(jsonPath("$.carpetaId").doesNotExist());
        mvc.perform(pedido).andExpect(status().isOk());
    }

    @Test
    @DisplayName("400 sin socioId o con un campo no declarado; no llega al caso de uso")
    void validacion() throws Exception {
        mvc.perform(post("/conversaciones")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"socioId\":\"" + SOCIO + "\",\"clienteId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/conversaciones")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu151);
    }

    @Test
    @DisplayName("503 AP-CU151-03 si publicidad no responde; 422 AP-CU151-02; 404 si el socio no existe")
    void desenlaces() throws Exception {
        var pedido = post("/conversaciones")
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo());
        when(cu151.iniciar(eq(SOCIO), any(), any()))
                .thenThrow(ErroresDelChat.socioNoVerificable())
                .thenThrow(ErroresDelChat.publicacionDeOtroSocio())
                .thenThrow(ErroresDelChat.noEncontrado());
        mvc.perform(pedido)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU151-03"));
        mvc.perform(pedido)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU151-02"));
        mvc.perform(pedido).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("404 al ver una conversacion ajena, sin contar si existe")
    void ajena() throws Exception {
        when(cu151.ver(eq(CONVERSACION), any())).thenThrow(ErroresDelChat.noEncontrado());
        mvc.perform(get("/conversaciones/" + CONVERSACION).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName("200 la pagina de las propias con su cursor; 400 AP-VAL-02 con un cursor ilegible")
    void listado() throws Exception {
        when(cu151.listarMias(eq(20), eq(null), any()))
                .thenReturn(new Vistas.PaginaDeConversaciones(List.of(vista(false)), "siguiente"));
        when(cu151.listarMias(eq(20), eq("roto"), any())).thenThrow(new Cursor.Ilegible());
        mvc.perform(get("/conversaciones").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].conversacionId").value(CONVERSACION.toString()))
                .andExpect(jsonPath("$.proximoCursor").value("siguiente"));
        mvc.perform(get("/conversaciones?cursor=roto").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        mvc.perform(get("/conversaciones?limite=51").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("401 sin token y 403 con otro rol: no llegan al caso de uso")
    void matrizNegativa() throws Exception {
        mvc.perform(post("/conversaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/conversaciones/" + CONVERSACION).with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/conversaciones").with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Retry-After"));
        verifyNoInteractions(cu151);
    }

    @Test
    @DisplayName("CU-156: bloquear 200, desbloquear el del otro lado 409 AP-CU156-01, ajena 404, silencio fuera de la"
            + " lista 400 por esquema, 422 AP-CU156-02 del caso de uso y preferencias globales")
    void bloqueoYPreferencias() throws Exception {
        String c = "/conversaciones/" + CONVERSACION;
        when(cu156.bloquear(eq(CONVERSACION), any())).thenReturn(vista(false)).thenThrow(ErroresDelChat.noEncontrado());
        when(cu156.desbloquear(eq(CONVERSACION), any())).thenThrow(ErroresDelChat.bloqueoDelOtroLado());
        when(cu156.preferencias(eq(CONVERSACION), eq("OCHO_HORAS"), eq(null), any()))
                .thenReturn(new Vistas.VistaPreferencias(Silencio.OCHO_HORAS, CREADA.plusHours(8), false))
                .thenThrow(ErroresDelChat.silencioInvalido());
        when(cu156.vistoGlobalApagado(any())).thenReturn(false);
        when(cu156.apagarVistoGlobal(eq(true), any())).thenReturn(true);
        var p = Sesiones.como("PARTICIPANTE", "PARTICIPANTE");

        mvc.perform(put(c + "/bloqueo").with(p)).andExpect(status().isOk());
        mvc.perform(put(c + "/bloqueo").with(p)).andExpect(status().isNotFound());
        mvc.perform(delete(c + "/bloqueo").with(p))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU156-01"));
        var silencio = put(c + "/preferencias")
                .with(p)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"silencio\":\"OCHO_HORAS\"}");
        mvc.perform(silencio)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.silencio").value("OCHO_HORAS"));
        mvc.perform(silencio)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU156-02"));
        mvc.perform(put(c + "/preferencias")
                        .with(p)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"silencio\":\"DOS_DIAS\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/conversaciones/preferencias").with(p))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vistoDesactivadoGlobal").value(false));
        mvc.perform(put("/conversaciones/preferencias")
                        .with(p)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vistoDesactivadoGlobal\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vistoDesactivadoGlobal").value(true));
        mvc.perform(put(c + "/bloqueo")).andExpect(status().isUnauthorized());
    }
}
