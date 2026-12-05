package bo.aportaya.conversaciones.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153ListarEventos;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.ConversacionNoVisible;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EventoEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.FueraDelFeed;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-153 · el contrato HTTP de las rutas de tiempo real (lote L2): forma de la respuesta y matriz negativa (sin
 * sesion, sin permiso, sin sesion_id, limite). Los casos de uso son dobles: lo que hacen se prueba en
 * {@code tiempo_real/CU153*Test} contra PostgreSQL real.
 */
@PruebaWeb(ConversacionesController.class)
class TiempoRealWebTest {

    private static final String BOLETOS = "/conversaciones/tiempo-real/boletos";
    private static final UUID SESION = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String BOLETO = "q0XbM1n7pV4cR2sT8uW6yZ0aB3dE5fG7hJ9kL1mN3pQ";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU153EmitirBoleto cu153Boleto;

    @MockitoBean
    private CU153ListarEventos cu153Feed;

    @MockitoBean
    private bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura cu153Lectura;

    private static final UUID CONV = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String EVENTOS = "/conversaciones/" + CONV + "/eventos";

    @Test
    @DisplayName("Escenario: emitir un boleto — 201 con boleto, vencimiento, ruta por Kong y subprotocolo")
    void emitirBoletoDevuelveLaFormaDelContrato() throws Exception {
        when(cu153Boleto.emitir(any(), eq(SESION)))
                .thenReturn(new CU153EmitirBoleto.BoletoEmitido(BOLETO, OffsetDateTime.parse("2026-12-05T14:33:00Z")));

        mvc.perform(post(BOLETOS).with(Sesiones.enSesion(Sesiones.USUARIO, SESION, "PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.boleto").value(BOLETO))
                .andExpect(jsonPath("$.ruta").value("/api/v1/conversaciones/tiempo-real"))
                .andExpect(jsonPath("$.subprotocolo").value("aportaya.chat.v1"))
                .andExpect(jsonPath("$.venceEn").exists());
    }

    @Test
    @DisplayName("401: sin sesion no se emite boleto")
    void sinSesionNoHayBoleto() throws Exception {
        mvc.perform(post(BOLETOS)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu153Boleto);
    }

    @Test
    @DisplayName("403: sin el permiso de participante no se emite boleto")
    void sinPermisoNoHayBoleto() throws Exception {
        mvc.perform(post(BOLETOS).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        verifyNoInteractions(cu153Boleto);
    }

    @Test
    @DisplayName("401: un token sin sesion_id no canjea boleto (no habria sesion que revocar)")
    void sinSesionIdNoHayBoleto() throws Exception {
        mvc.perform(post(BOLETOS).with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu153Boleto);
    }

    @Test
    @DisplayName("429: una app que reconecta en bucle choca con el tope de boletos por minuto")
    void topeDeBoletos() throws Exception {
        when(cu153Boleto.emitir(any(), eq(SESION))).thenThrow(new LimiteDeUsoExcedido(Duration.ofMinutes(1)));

        mvc.perform(post(BOLETOS).with(Sesiones.enSesion(Sesiones.USUARIO, SESION, "PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    @DisplayName("Escenario: reanudar por version — 200 con los eventos en orden y ultimaVersion")
    void listarEventos() throws Exception {
        var evento = new EventoEnVivo(
                CONV,
                8,
                "ENTREGADO",
                null,
                null,
                Map.of("lado", "SOCIO", "hastaSecuencia", 5),
                OffsetDateTime.parse("2026-12-05T14:32:00Z"),
                UUID.randomUUID(),
                UUID.randomUUID());
        when(cu153Feed.listar(any(), eq(CONV), eq(7L), eq(200)))
                .thenReturn(new CU153ListarEventos.Pagina(List.of(evento), 8));

        mvc.perform(get(EVENTOS + "?desdeVersion=7").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ultimaVersion").value(8))
                .andExpect(jsonPath("$.elementos[0].version").value(8))
                .andExpect(jsonPath("$.elementos[0].tipoEvento").value("ENTREGADO"))
                .andExpect(jsonPath("$.elementos[0].datos.hastaSecuencia").value(5));
    }

    @Test
    @DisplayName("409 AP-CU153-02: la version ya no esta en el feed")
    void fueraDelFeed() throws Exception {
        when(cu153Feed.listar(any(), eq(CONV), anyLong(), anyInt())).thenThrow(new FueraDelFeed());

        mvc.perform(get(EVENTOS + "?desdeVersion=0").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU153-02"));
    }

    @Test
    @DisplayName("404: conversacion ajena o inexistente, la misma respuesta (BOLA)")
    void eventosDeAjena() throws Exception {
        when(cu153Feed.listar(any(), eq(CONV), anyLong(), anyInt())).thenThrow(new ConversacionNoVisible());

        mvc.perform(get(EVENTOS + "?desdeVersion=0").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("400: limite fuera de 1..500 o desdeVersion negativo no llega al caso de uso")
    void limiteFueraDeRango() throws Exception {
        mvc.perform(get(EVENTOS + "?desdeVersion=0&limite=501").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isBadRequest());
        mvc.perform(get(EVENTOS + "?desdeVersion=-1").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu153Feed);
    }

    @Test
    @DisplayName("403: sin permiso de participante no se leen eventos")
    void eventosSinPermiso() throws Exception {
        mvc.perform(get(EVENTOS + "?desdeVersion=0").with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu153Feed);
    }

    private static final String LECTURA = "/conversaciones/" + CONV + "/lectura";

    private org.springframework.test.web.servlet.ResultActions marcar(String cuerpo) throws Exception {
        return mvc.perform(post(LECTURA)
                .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("Escenario: marcar lectura — 200 con la posicion vigente (nunca retrocede)")
    void marcarLectura() throws Exception {
        when(cu153Lectura.marcar(any(), eq(CONV), eq(5L)))
                .thenReturn(
                        new bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura.Posicion(CONV, 9, 9));

        marcar("{\"hastaSecuencia\":5}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversacionId").value(CONV.toString()))
                .andExpect(jsonPath("$.ultimaSecuenciaEntregada").value(9))
                .andExpect(jsonPath("$.ultimaSecuenciaLeida").value(9));
    }

    @Test
    @DisplayName("422 AP-CU153-03: hastaSecuencia mayor que la ultima secuencia")
    void lecturaFueraDeRango() throws Exception {
        when(cu153Lectura.marcar(any(), eq(CONV), anyLong()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura.FUERA_DE_RANGO,
                        "fuera de rango"));

        marcar("{\"hastaSecuencia\":99}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU153-03"));
    }

    @Test
    @DisplayName("404: marcar lectura en una conversacion ajena o inexistente, la misma respuesta (BOLA)")
    void lecturaDeAjena() throws Exception {
        when(cu153Lectura.marcar(any(), eq(CONV), anyLong())).thenThrow(new ConversacionNoVisible());

        marcar("{\"hastaSecuencia\":1}").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("400: hastaSecuencia negativo o un campo fuera del contrato no llegan al caso de uso")
    void lecturaInvalida() throws Exception {
        marcar("{\"hastaSecuencia\":-1}").andExpect(status().isBadRequest());
        marcar("{\"hastaSecuencia\":1,\"usuarioId\":\"x\"}").andExpect(status().isBadRequest());
        marcar("{}").andExpect(status().isBadRequest());
        verifyNoInteractions(cu153Lectura);
    }

    @Test
    @DisplayName("403: sin permiso de participante no se marca lectura")
    void lecturaSinPermiso() throws Exception {
        mvc.perform(post(LECTURA)
                        .with(Sesiones.sinPermisos())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"hastaSecuencia\":1}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu153Lectura);
    }
}
