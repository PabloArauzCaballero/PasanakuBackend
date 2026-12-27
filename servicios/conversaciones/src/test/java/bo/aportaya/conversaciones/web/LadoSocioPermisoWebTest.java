package bo.aportaya.conversaciones.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.chat.CU151IniciarConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.CU152EnviarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * El lado SOCIO del chat con la sesion de un usuario de socio real (CU-145): rol global ANUNCIANTE con el permiso
 * PORTAL_SOCIO y SIN PARTICIPANTE. La guardia de ruta lo deja pasar; el acceso por objeto (AccesoPorBase, 404) lo
 * prueba AccesoDelLadoSocioRepositorioTest contra base real. Los casos de uso son dobles: aqui se prueba solo la guardia.
 */
@PruebaWeb(ConversacionesController.class)
class LadoSocioPermisoWebTest {

    static final UUID C = UUID.fromString("c1520000-0000-4000-8000-0000000000c1");
    static final UUID M = UUID.fromString("c1520000-0000-4000-8000-0000000000d1");
    static final UUID S = UUID.fromString("c47a0000-0000-4000-8000-0000000000a1");
    static final UUID ID_CLIENTE = UUID.fromString("c1520000-0000-4000-8000-0000000000e1");
    static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 7, 12, 0, 0, 0, ZoneOffset.UTC);
    static final String JSON = "{\"idCliente\":\"" + ID_CLIENTE + "\",\"tipo\":\"TEXTO\",\"texto\":\"hola\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU151IniciarConversacion cu151;

    @MockitoBean
    private CU152EnviarMensaje cu152;

    private static MockHttpServletRequestBuilder enviar() {
        return post("/conversaciones/" + C + "/mensajes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON);
    }

    private static Vistas.VistaMensaje vistaDelSocio() {
        return new Vistas.VistaMensaje(
                M,
                C,
                1,
                1,
                ID_CLIENTE,
                Lado.SOCIO,
                true,
                "TEXTO",
                "hola",
                null,
                null,
                null,
                null,
                "VISIBLE",
                false,
                false,
                List.of(),
                EN,
                false);
    }

    @Test
    @DisplayName("Dado ANUNCIANTE con PORTAL_SOCIO (sin PARTICIPANTE) · Cuando envia un mensaje · Entonces 201, no 403")
    void usuarioDeSocioEnvia() throws Exception {
        when(cu152.enviarComo(eq(C), any(), any())).thenReturn(vistaDelSocio());
        mvc.perform(enviar().with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Dado ANUNCIANTE con PORTAL_SOCIO · Cuando el caso de uso dice 404 por objeto · Entonces 404")
    void elObjetoSigueDecidiendo() throws Exception {
        when(cu152.enviarComo(eq(C), any(), any())).thenThrow(ErroresDelChat.noEncontrado());
        mvc.perform(enviar().with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))).andExpect(status().isNotFound());
    }

    /** Una operacion del lado SOCIO: nombre legible y fabrica (un builder se contamina al usar {@code with}). */
    record Operacion(String nombre, Supplier<MockHttpServletRequestBuilder> peticion) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    private static Operacion op(String nombre, Supplier<MockHttpServletRequestBuilder> peticion) {
        return new Operacion(nombre, peticion);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String cuerpo) {
        return b.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    /** Las operaciones del lado SOCIO que el portal llama (contrato conversaciones.yaml). */
    static Stream<Operacion> operacionesDelLadoSocio() {
        String c = "/conversaciones/" + C;
        String m = c + "/mensajes/" + M;
        String s = "/conversaciones/socios/" + S;
        UUID x = UUID.randomUUID();
        return Stream.of(
                op("listarBandejaDelSocio", () -> get(s + "/bandeja")),
                op("listarCarpetasDelSocio", () -> get(s + "/carpetas")),
                op("crearCarpeta", () -> json(post(s + "/carpetas"), "{\"nombre\":\"Pedidos\"}")),
                op("editarCarpeta", () -> json(patch(s + "/carpetas/" + x), "{\"nombre\":\"x\"}")),
                op("borrarCarpeta", () -> delete(s + "/carpetas/" + x)),
                op("moverConversacionACarpeta", () -> json(put(c + "/carpeta"), "{}")),
                op("verConversacion", () -> get(c)),
                op("listarMensajes", () -> get(c + "/mensajes")),
                op("enviarMensaje", () -> json(post(c + "/mensajes"), JSON)),
                op("subirAdjunto", () -> multipart(c + "/adjuntos")),
                op("verAdjunto", () -> get(c + "/adjuntos/" + x)),
                op("verContenidoDeAdjunto", () -> get(c + "/adjuntos/" + x + "/contenido")),
                op("reaccionarAMensaje", () -> json(put(m + "/reaccion"), "{\"reaccion\":\"GRACIAS\"}")),
                op("quitarReaccion", () -> delete(m + "/reaccion")),
                op("borrarMensaje", () -> json(post(m + "/borrado"), "{\"paraTodos\":false}")),
                op("denunciarMensaje", () -> json(post(m + "/denuncia"), "{\"motivo\":\"SPAM\"}")),
                op("marcarLectura", () -> json(post(c + "/lectura"), "{}")),
                op("listarEventosDeConversacion", () -> get(c + "/eventos")),
                op("bloquearConversacion", () -> put(c + "/bloqueo")),
                op("desbloquearConversacion", () -> delete(c + "/bloqueo")),
                op("cambiarPreferenciasDeConversacion", () -> json(put(c + "/preferencias"), "{}")),
                op("verPreferenciasDeChat", () -> get("/conversaciones/preferencias")),
                op("cambiarPreferenciasDeChat", () -> json(put("/conversaciones/preferencias"), "{}")),
                op("emitirBoletoDeTiempoReal", () -> post("/conversaciones/tiempo-real/boletos")));
    }

    @ParameterizedTest
    @MethodSource("operacionesDelLadoSocio")
    @DisplayName("PORTAL_SOCIO pasa la guardia en cada operacion del lado SOCIO (ni 401 ni 403)")
    void portalSocioPasaLaGuardia(Operacion o) throws Exception {
        int estado = mvc.perform(o.peticion().get().with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(estado).as("la guardia no debe negar a PORTAL_SOCIO").isNotIn(401, 403);
    }

    @ParameterizedTest
    @MethodSource("operacionesDelLadoSocio")
    @DisplayName("Un rol sin PARTICIPANTE ni PORTAL_SOCIO recibe 403 y sin token 401 en cada operacion")
    void sinNingunoDeLosDos(Operacion o) throws Exception {
        mvc.perform(o.peticion().get().with(Sesiones.como("SOPORTE", "SOPORTE_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(o.peticion().get().with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(o.peticion().get()).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("iniciarConversacion es solo del cliente: PORTAL_SOCIO recibe 403 y el cliente sigue pasando")
    void iniciarSigueSiendoDelCliente() throws Exception {
        var inicio =
                post("/conversaciones").contentType(MediaType.APPLICATION_JSON).content("{\"socioId\":\"" + S + "\"}");
        mvc.perform(inicio.with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))).andExpect(status().isForbidden());
        verifyNoInteractions(cu151);
        int estado = mvc.perform(inicio.with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andReturn()
                .getResponse()
                .getStatus();
        assertThat(estado).isNotIn(401, 403);
    }

    @Test
    @DisplayName("El cliente (PARTICIPANTE) sigue enviando igual que antes")
    void elClienteSigueIgual() throws Exception {
        when(cu152.enviarComo(eq(C), any(), any())).thenReturn(vistaDelSocio());
        mvc.perform(enviar().with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isCreated());
    }
}
