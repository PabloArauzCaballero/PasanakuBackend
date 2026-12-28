package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Atencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.FotoDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Pagina;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaMensaje;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.dominio.tiempo_real.AmbitoDeBoleto;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.io.ByteArrayInputStream;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-160 por HTTP: contrato, idempotencia, errores y la matriz negativa. La base la prueba CU160PedirAyudaTest. */
@PruebaWeb(ConversacionesController.class)
class SoporteWebTest {

    static final UUID T = UUID.fromString("c1600000-0000-4000-8000-0000000000a1");
    static final UUID A = UUID.fromString("c1600000-0000-4000-8000-0000000000b1");
    static final OffsetDateTime EN = OffsetDateTime.of(2026, 12, 21, 12, 0, 0, 0, ZoneOffset.UTC);
    static final String MENSAJE = "{\"idCliente\":\"" + A + "\",\"texto\":\"hola\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU160PedirAyuda pedir;

    @MockitoBean
    private CU160Conversar conversar;

    @MockitoBean
    private AdjuntosDelTicket adjuntos;

    @MockitoBean
    private CU153EmitirBoleto boletos;

    @MockitoBean
    private bo.aportaya.conversaciones.aplicacion.soporte.TitularDelTicket titulares;

    @Test
    @DisplayName("el titular de un ticket lo pide solo el servicio de aportes: sin sesion 401, una persona 403")
    void titularSoloElServicio() throws Exception {
        var ruta = "/conversaciones/tickets-de-soporte/{ticketId}/titular/{usuarioId}";
        mvc.perform(get("/conversaciones/tickets-de-soporte/{ticketId}/titular/{usuarioId}", T, A))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/conversaciones/tickets-de-soporte/{ticketId}/titular/{usuarioId}", T, A)
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(titulares);

        when(titulares.esDe(eq(T), eq(A), any())).thenReturn(false);
        mvc.perform(get(ruta, T, A).with(Sesiones.como("SERVICIO_APORTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propio").value(false));
    }

    static VistaTicket ticket(boolean repetido) {
        return new VistaTicket(
                T,
                "SOP-ABCDEFGH",
                "PAGOS",
                "No veo mi pago",
                "ABIERTO",
                null,
                1,
                0,
                EN,
                EN,
                null,
                null,
                repetido,
                null,
                null,
                false);
    }

    static VistaMensaje mensaje(boolean repetido) {
        return new VistaMensaje(A, T, 2, "PERSONA", true, A, "hola", null, EN, repetido);
    }

    static RequestPostProcessor persona() {
        return Sesiones.enSesion(Sesiones.USUARIO, A, "PARTICIPANTE", "PARTICIPANTE");
    }

    private static final String ALTA =
            """
            {"idCliente":"c1600000-0000-4000-8000-0000000000b1","categoria":"PAGOS","asunto":"No veo mi pago",
             "descripcion":"Pague ayer"}""";

    @Test
    @DisplayName("la foto la sirve este servicio: bytes, tipo de imagen y sin cache; nunca un enlace al almacen")
    void foto() throws Exception {
        byte[] bytes = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};
        when(adjuntos.ver(eq(T), eq(A), eq(Lado.PERSONA), any(), any()))
                .thenReturn(new FotoDelTicket(new ByteArrayInputStream(bytes), bytes.length, "image/jpeg"))
                .thenThrow(ErroresDeSoporte.noEncontrado());
        var pedido = get("/conversaciones/soporte/tickets/" + T + "/adjuntos/" + A)
                .with(persona())
                .accept(MediaType.APPLICATION_OCTET_STREAM, MediaType.APPLICATION_JSON);
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(content().bytes(bytes))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(pedido).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("abrir: 201; el reintento 200; tope 409; un campo de mas o una categoria inventada 400")
    void abrir() throws Exception {
        when(pedir.abrir(any(), any()))
                .thenReturn(ticket(false))
                .thenReturn(ticket(true))
                .thenThrow(ErroresDeSoporte.demasiadosAbiertos());
        var pedido = post("/conversaciones/soporte/tickets")
                .with(persona())
                .contentType(MediaType.APPLICATION_JSON)
                .content(ALTA);
        mvc.perform(pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("SOP-ABCDEFGH"))
                .andExpect(jsonPath("$.prioridad").doesNotExist())
                .andExpect(jsonPath("$.operador").doesNotExist())
                .andExpect(jsonPath("$.version").doesNotExist());
        mvc.perform(pedido).andExpect(status().isOk());
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU160-01"));
        for (String malo : List.of(
                ALTA.replace("PAGOS", "CUALQUIERA"),
                ALTA.replace("\"asunto\"", "\"prioridad\":\"URGENTE\",\"asunto\""),
                ALTA.replace("No veo mi pago", "x"))) {
            mvc.perform(post("/conversaciones/soporte/tickets")
                            .with(persona())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("un ticket ajeno responde 404 en cada operacion, sin decir si existe")
    void ajeno() throws Exception {
        var no = ErroresDeSoporte.noEncontrado();
        when(pedir.ver(any(), any())).thenThrow(no);
        when(pedir.cerrar(any(), any())).thenThrow(no);
        when(conversar.escribir(any(), eq(Lado.PERSONA), any(), any(), any(), any()))
                .thenThrow(no);
        when(conversar.listar(any(), eq(Lado.PERSONA), any(), any(), anyInt(), any(), any()))
                .thenThrow(no);
        when(adjuntos.subir(any(), eq(Lado.PERSONA), any(), any())).thenThrow(no);
        when(adjuntos.ver(any(), any(), eq(Lado.PERSONA), any(), any())).thenThrow(no);
        doThrow(no).when(conversar).leer(any(), eq(Lado.PERSONA), anyLong(), any());

        mvc.perform(get("/conversaciones/soporte/tickets/" + T).with(persona()))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ajen"))));
        mvc.perform(post("/conversaciones/soporte/tickets/" + T + "/cierre").with(persona()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/tickets/" + T + "/mensajes")
                        .with(persona())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MENSAJE))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/tickets/" + T + "/mensajes").with(persona()))
                .andExpect(status().isNotFound());
        mvc.perform(multipart("/conversaciones/soporte/tickets/" + T + "/adjuntos")
                        .file(new MockMultipartFile("archivo", new byte[] {1}))
                        .with(persona()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/conversaciones/soporte/tickets/" + T + "/adjuntos/" + A)
                        .with(persona()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/conversaciones/soporte/tickets/" + T + "/lectura")
                        .with(persona())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hastaSecuencia\":1}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("un operador sin rol de participante no usa las rutas de la persona: 403")
    void operadorNoEsPersona() throws Exception {
        mvc.perform(get("/conversaciones/soporte/tickets").with(Sesiones.como("OPERADOR", "TICKET_ATENDER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(pedir);
    }

    @Test
    @DisplayName("escribir: 201, reintento 200, cerrado 409 y limite 429 con Retry-After")
    void escribir() throws Exception {
        when(conversar.escribir(eq(T), eq(Lado.PERSONA), eq(A), eq("hola"), any(), any()))
                .thenReturn(mensaje(false))
                .thenReturn(mensaje(true))
                .thenThrow(ErroresDeSoporte.cerrado())
                .thenThrow(ErroresDeSoporte.limite(Duration.ofSeconds(12)));
        var pedido = post("/conversaciones/soporte/tickets/" + T + "/mensajes")
                .with(persona())
                .contentType(MediaType.APPLICATION_JSON)
                .content(MENSAJE);
        mvc.perform(pedido).andExpect(status().isCreated());
        mvc.perform(pedido).andExpect(status().isOk());
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU160-03"));
        mvc.perform(pedido)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "12"))
                .andExpect(jsonPath("$.codigo").value("AP-CU160-04"));
    }

    @Test
    @DisplayName("horario y mis tickets: 200; el boleto sale con el ambito de la persona")
    void lecturasYBoleto() throws Exception {
        when(pedir.atencion())
                .thenReturn(new Atencion(
                        List.of(DayOfWeek.MONDAY),
                        LocalTime.of(8, 30),
                        LocalTime.of(18, 30),
                        "America/La_Paz",
                        true,
                        600));
        when(pedir.listar(anyInt(), any(), any())).thenReturn(new Pagina<>(List.of(ticket(false)), null));
        when(boletos.emitir(any(), any(), eq(AmbitoDeBoleto.SOPORTE_PERSONA)))
                .thenReturn(new CU153EmitirBoleto.BoletoEmitido("b".repeat(43), EN));
        mvc.perform(get("/conversaciones/soporte/horario").with(persona()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dias[0]").value("LUNES"))
                .andExpect(jsonPath("$.desde").value("08:30"));
        mvc.perform(get("/conversaciones/soporte/tickets").with(persona()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos.length()").value(1));
        mvc.perform(post("/conversaciones/soporte/tiempo-real/boletos").with(persona()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subprotocolo").value("aportaya.chat.v1"));
    }
}
