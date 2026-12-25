package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.soporte.AdjuntosDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160PedirAyuda;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Pagina;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-160 con la sesion restringida (CU-134): lo que se abre, lo que no, y el interruptor apagado. */
@PruebaWeb(ConversacionesController.class)
class CuentaSuspendidaEnSoporteWebTest {

    private static final String RUTA = "/conversaciones/soporte/tickets";
    private static final String UNO = RUTA + "/" + SoporteWebTest.T;
    private static final String ALTA =
            """
            {"idCliente":"c1600000-0000-4000-8000-0000000000b1","categoria":"CUENTA","asunto":"No puedo entrar",
             "descripcion":"Que tengo que hacer"}""";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ConfigurableEnvironment entorno;

    @MockitoBean
    private CU160PedirAyuda pedir;

    @MockitoBean
    private CU160Conversar conversar;

    @MockitoBean
    private AdjuntosDelTicket adjuntos;

    @BeforeEach
    void apagado() {
        interruptor("false");
    }

    private void interruptor(String valor) {
        entorno.getPropertySources().remove("suspendida");
        entorno.getPropertySources()
                .addFirst(new MockPropertySource("suspendida")
                        .withProperty("aportaya.conversaciones.cuenta-suspendida.pedir-soporte", valor));
    }

    private void niega(MockHttpServletRequestBuilder pedido) throws Exception {
        mvc.perform(pedido.with(Sesiones.restringida("PARTICIPANTE")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-02"));
    }

    private static MockHttpServletRequestBuilder json(String ruta, String cuerpo) {
        return post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @Test
    @DisplayName(
            "rechaza · con el interruptor apagado, ninguna ruta de soporte atiende a la sesion restringida (AP-SEG-02)")
    void conElInterruptorApagado() throws Exception {
        niega(get(RUTA));
        niega(get(UNO));
        niega(get(UNO + "/mensajes"));
        niega(json(RUTA, ALTA));
        niega(json(UNO + "/mensajes", SoporteWebTest.MENSAJE));
        niega(post("/conversaciones/soporte/tiempo-real/boletos"));
        verifyNoInteractions(pedir, conversar);
    }

    @Test
    @DisplayName("encendido: lista, abre y contesta lo suyo; el tope del dia es 429 AP-CU160-11 con Retry-After")
    void encendido() throws Exception {
        interruptor("true");
        when(pedir.listar(anyInt(), any(), any()))
                .thenReturn(new Pagina<>(List.of(SoporteWebTest.ticket(false)), null));
        when(pedir.abrir(any(), any()))
                .thenReturn(SoporteWebTest.ticket(false))
                .thenThrow(ErroresDeSoporte.casosDelDia(Duration.ofHours(5)));
        when(conversar.escribir(any(), any(), any(), any(), any(), any())).thenReturn(SoporteWebTest.mensaje(false));
        var restringida = Sesiones.restringida("PARTICIPANTE");

        mvc.perform(get(RUTA).with(restringida))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.elementos[0].cuentaSuspendida").doesNotExist());
        mvc.perform(json(RUTA, ALTA).with(restringida)).andExpect(status().isCreated());
        mvc.perform(json(RUTA, ALTA).with(restringida))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "18000"))
                .andExpect(jsonPath("$.codigo").value("AP-CU160-11"));
        mvc.perform(json(UNO + "/mensajes", SoporteWebTest.MENSAJE).with(restringida))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName(
            "rechaza · ni encendido se sube una foto, se cierra el caso, se usa el chat del marketplace o la bandeja")
    void loQueNoSeAbre() throws Exception {
        interruptor("true");
        niega(multipart(UNO + "/adjuntos").file("archivo", new byte[] {1}));
        niega(post(UNO + "/cierre"));
        niega(get("/conversaciones"));
        niega(post("/conversaciones/tiempo-real/boletos"));
        mvc.perform(get("/conversaciones/soporte/atencion/tickets")
                        .with(Sesiones.restringida("PARTICIPANTE", "TICKET_ATENDER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-02"));
        verifyNoInteractions(pedir, conversar, adjuntos);
    }
}
