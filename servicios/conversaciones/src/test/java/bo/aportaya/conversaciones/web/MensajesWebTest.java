package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU151IniciarConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152EnviarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.CU154Reaccionar;
import bo.aportaya.conversaciones.aplicacion.chat.CU157BorrarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CU-152 por HTTP: 201 y 200 del reintento, la ubicacion como cadena exacta (C10), y los desenlaces 404, 409, 422 y
 * 429 con Retry-After. El caso de uso es un doble; la base la prueban CU152EnviarMensajeTest y sus hermanas.
 */
@PruebaWeb(ConversacionesController.class)
class MensajesWebTest {

    static final UUID C = UUID.fromString("c1520000-0000-4000-8000-0000000000c1");
    static final UUID M = UUID.fromString("c1520000-0000-4000-8000-0000000000d1");
    static final UUID ID_CLIENTE = UUID.fromString("c1520000-0000-4000-8000-0000000000e1");
    static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU151IniciarConversacion cu151;

    @MockitoBean
    private CU152EnviarMensaje cu152;

    @MockitoBean
    private CU152Adjuntos adjuntos;

    @MockitoBean
    private CU154Reaccionar cu154;

    @MockitoBean
    private CU157BorrarMensaje cu157;

    static Vistas.VistaMensaje vista(boolean repetido, String tipo, BigDecimal lat, BigDecimal lon) {
        return new Vistas.VistaMensaje(
                M,
                C,
                7,
                9,
                ID_CLIENTE,
                Lado.CLIENTE,
                true,
                tipo,
                lat == null ? "hola" : null,
                null,
                lat,
                lon,
                lat == null ? null : "Plaza",
                "VISIBLE",
                false,
                false,
                List.of(),
                EN,
                repetido);
    }

    private MockHttpServletRequestBuilder enviar(String cuerpo) {
        return post("/conversaciones/" + C + "/mensajes")
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static String texto() {
        return "{\"idCliente\":\"" + ID_CLIENTE + "\",\"tipo\":\"TEXTO\",\"texto\":\"hola\"}";
    }

    @Test
    @DisplayName("201 al enviar y 200 en el reintento del mismo idCliente, con el mismo mensaje")
    void enviadoYRepetido() throws Exception {
        when(cu152.enviarComo(eq(C), any(), any()))
                .thenReturn(vista(false, "TEXTO", null, null))
                .thenReturn(vista(true, "TEXTO", null, null));
        mvc.perform(enviar(texto()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mensajeId").value(M.toString()))
                .andExpect(jsonPath("$.secuencia").value(7))
                .andExpect(jsonPath("$.version").value(9))
                .andExpect(jsonPath("$.idCliente").value(ID_CLIENTE.toString()))
                .andExpect(jsonPath("$.estado").value("VISIBLE"));
        mvc.perform(enviar(texto()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensajeId").value(M.toString()));
    }

    @Test
    @DisplayName("la ubicacion entra y sale como cadena decimal exacta, nunca como number")
    void ubicacionExacta() throws Exception {
        when(cu152.enviarComo(
                        eq(C),
                        argThat(m -> new BigDecimal("-17.78333").equals(m.latitud())
                                && new BigDecimal("-63.18").equals(m.longitud())),
                        any()))
                .thenReturn(vista(false, "UBICACION", new BigDecimal("-17.78333"), new BigDecimal("-63.18000")));
        mvc.perform(enviar("{\"idCliente\":\"" + ID_CLIENTE + "\",\"tipo\":\"UBICACION\",\"ubicacion\":"
                        + "{\"latitud\":\"-17.78333\",\"longitud\":\"-63.18\",\"etiqueta\":\"Plaza\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ubicacion.latitud").value("-17.78333"))
                .andExpect(jsonPath("$.ubicacion.longitud").value("-63.18000"))
                .andExpect(jsonPath("$.texto").doesNotExist());
    }

    @Test
    @DisplayName("400 por esquema: tipo SISTEMA, coordenada como number, campo no declarado; no llega al caso de uso")
    void esquema() throws Exception {
        mvc.perform(enviar("{\"idCliente\":\"" + ID_CLIENTE + "\",\"tipo\":\"SISTEMA\",\"texto\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(enviar("{\"idCliente\":\"" + ID_CLIENTE + "\",\"tipo\":\"UBICACION\",\"ubicacion\":"
                        + "{\"latitud\":\"-17.7833333\",\"longitud\":\"-63.18\"}}"))
                .andExpect(status().isBadRequest());
        mvc.perform(enviar("{\"idCliente\":\"" + ID_CLIENTE + "\",\"tipo\":\"TEXTO\",\"texto\":\"x\",\"autorId\":\""
                        + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu152);
    }

    @Test
    @DisplayName("404 ajena, 409 AP-CU152-01 bloqueada, 422 AP-CU152-02 y AP-CU152-04, 429 AP-CU152-05 con Retry-After")
    void desenlaces() throws Exception {
        when(cu152.enviarComo(eq(C), any(), any()))
                .thenThrow(ErroresDelChat.noEncontrado())
                .thenThrow(ErroresDelChat.bloqueada())
                .thenThrow(ErroresDelChat.contenidoIncoherente("un texto lleva solo texto"))
                .thenThrow(ErroresDelChat.idClienteDeOtroMensaje())
                .thenThrow(new ErroresDelChat.LimiteDeEnvio(Duration.ofMillis(41_500)));
        mvc.perform(enviar(texto())).andExpect(status().isNotFound());
        mvc.perform(enviar(texto()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU152-01"));
        mvc.perform(enviar(texto()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU152-02"));
        mvc.perform(enviar(texto()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU152-04"));
        mvc.perform(enviar(texto()))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "42"))
                .andExpect(jsonPath("$.codigo").value("AP-CU152-05"));
    }

    @Test
    @DisplayName(
            "listar: 200 con la pagina, 400 AP-VAL-02 con antes y despues juntos, 401 sin token y 403 con otro rol")
    void listar() throws Exception {
        when(cu152.listar(eq(C), eq(null), eq(null), eq(20), any()))
                .thenReturn(new Vistas.PaginaDeMensajes(List.of(vista(false, "TEXTO", null, null)), true, false));
        when(cu152.listar(eq(C), eq(5L), eq(2L), eq(20), any()))
                .thenThrow(new ErroresDelChat.ConsultaInvalida("no van juntos"));
        mvc.perform(get("/conversaciones/" + C + "/mensajes").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].texto").value("hola"))
                .andExpect(jsonPath("$.hayAnteriores").value(true));
        mvc.perform(get("/conversaciones/" + C + "/mensajes?antesDeSecuencia=5&despuesDeSecuencia=2")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        mvc.perform(get("/conversaciones/" + C + "/mensajes")).andExpect(status().isUnauthorized());
        mvc.perform(enviar(texto()).with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("subirAdjunto: 201 PENDIENTE; 422 AP-CU152-03; 409 AP-CU152-01; 503 AP-CU152-07; 401 sin token")
    void subirAdjunto() throws Exception {
        var archivo = new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8});
        when(adjuntos.subir(eq(C), any(), eq(null), any()))
                .thenReturn(new Vistas.VistaAdjunto(M, "image/jpeg", 2, null, null, null, "PENDIENTE"))
                .thenThrow(ErroresDelChat.adjuntoNoAdmitido("solo fotos"))
                .thenThrow(ErroresDelChat.bloqueada())
                .thenThrow(ErroresDelChat.almacenNoDisponible());
        var pedido = multipart("/conversaciones/" + C + "/adjuntos")
                .file(archivo)
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"));
        mvc.perform(pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.tipoDetectado").value("image/jpeg"))
                .andExpect(jsonPath("$.claveObjeto").doesNotExist());
        mvc.perform(pedido)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU152-03"));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU152-01"));
        mvc.perform(pedido)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU152-07"));
        mvc.perform(multipart("/conversaciones/" + C + "/adjuntos").file(archivo))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("verAdjunto: 200 con URL temporal; 404 si no es de la conversacion o la persona no participa")
    void verAdjunto() throws Exception {
        when(adjuntos.ver(eq(C), eq(M), any(), any()))
                .thenReturn(new Vistas.UrlDeAdjunto("https://archivos.ejemplo.invalid/x", EN.plusMinutes(5)))
                .thenThrow(ErroresDelChat.noEncontrado());
        var pedido = get("/conversaciones/" + C + "/adjuntos/" + M).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"));
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://archivos.ejemplo.invalid/x"));
        mvc.perform(pedido).andExpect(status().isNotFound());
    }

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
