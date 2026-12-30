package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.aplicacion.RegistrarOperacionDePlataforma;
import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** CU-189 por HTTP: la ruta es publica, asi que lo que importa es todo lo que rechaza. */
@PruebaWeb(PlataformaController.class)
class ErroresDeClienteWebTest {

    private static final String VALIDO =
            """
            {"superficie":"APP_WEB","version":"1.4.0","plataforma":"Chrome 131","pantalla":"/usuarios/4821934?ci=1",
             "tipo":"TypeError","pasos":["abrir (main.dart.js:1:2)","No se encontro a Ana"],
             "sesionId":"00000000-0000-4000-8000-0000000000f1","veces":2}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrarOperacionDePlataforma registrar;

    @MockitoBean
    private ConsultarOperacionDePlataforma consultar;

    @MockitoBean
    private CU159GestionarIncidente cu159;

    @MockitoBean
    private CU189RegistrarErrorDeCliente cu189;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU190AtenderErroresDeClientes cu190;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas cu191;

    @MockitoBean
    private bo.aportaya.auditoria.aplicacion.CU191ListarEnviosFallidos enviosFallidos;

    private ResultActions enviar(String cuerpo) throws Exception {
        return mvc.perform(post("/plataforma/errores-de-cliente")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("correcto · sin sesion: 202 sin cuerpo, y al caso de uso llega limpio")
    void recibe() throws Exception {
        enviar(VALIDO).andExpect(status().isAccepted()).andExpect(content().string(""));
        ArgumentCaptor<ErrorDeCliente> llega = ArgumentCaptor.forClass(ErrorDeCliente.class);
        verify(cu189).registrar(llega.capture(), any());
        assertThat(llega.getValue().pantalla()).isEqualTo("/usuarios/:id");
        assertThat(llega.getValue().pasos()).containsExactly("abrir (main.dart.js:1:2)");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "\"veces\":2 | \"veces\":2,\"mensaje\":\"Ana\"",
                "\"veces\":2 | \"veces\":0",
                "\"veces\":2 | \"veces\":1001",
                "\"APP_WEB\" | \"OTRA\"",
                "\"TypeError\" | \"No se encontro a Ana\"",
                "\"/usuarios/4821934?ci=1\" | \"usuarios\"",
                "\"1.4.0\" | \"1.4 de Ana\""
            })
    @DisplayName("invalido · un campo de mas o fuera de su forma: 400 sin llegar al caso de uso")
    void rechaza(String de, String a) throws Exception {
        assertThat(VALIDO).contains(de);
        enviar(VALIDO.replace(de, a)).andExpect(status().isBadRequest());
        verifyNoInteractions(cu189);
    }

    @Test
    @DisplayName("limite · mas de 8 KB: 413 sin leer el cuerpo")
    void grande() throws Exception {
        enviar(VALIDO + " ".repeat(8192)).andExpect(status().isPayloadTooLarge());
        verifyNoInteractions(cu189);
    }

    @Test
    @DisplayName("limite · demasiados: 429 con Retry-After")
    void demasiados() throws Exception {
        when(cu189.registrar(any(), any())).thenThrow(new LimiteDeUsoExcedido(Duration.ofSeconds(20)));
        enviar(VALIDO).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    private static final java.util.UUID ID = java.util.UUID.fromString("00000000-0000-4000-8000-0000000000d1");
    private static final String CLAVE = "a0000000-0000-4000-8000-0000000000c1";
    private static final String CAMBIO = "{\"desde\":\"NUEVO\",\"hacia\":\"EN_CURSO\",\"nota\":\"lo estoy mirando\"}";

    private static bo.aportaya.auditoria.dominio.GrupoDeErrores.Ficha unaFicha() {
        var cuando = java.time.OffsetDateTime.parse("2026-12-25T10:00:00Z");
        return new bo.aportaya.auditoria.dominio.GrupoDeErrores.Ficha(
                new bo.aportaya.auditoria.dominio.GrupoDeErrores(
                        ID,
                        "SITIO",
                        "TypeError",
                        java.util.Optional.empty(),
                        "/a",
                        "EN_CURSO",
                        5,
                        2,
                        "1.0.0",
                        cuando,
                        cuando,
                        java.util.Optional.empty()),
                java.util.List.of("abrir (main.js:1:2)"),
                java.util.List.of(),
                java.util.List.of());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder cambiar() {
        return post("/plataforma/errores-de-cliente/{id}/estado", ID)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(CAMBIO);
    }

    @Test
    @DisplayName("CU-190 · leer y mover con su permiso: 200")
    void atiende() throws Exception {
        when(cu190.ficha(any(), any())).thenReturn(unaFicha());
        when(cu189.descartadosEnLaUltimaHora()).thenReturn(7);
        when(cu190.cambiarEstado(any(), any(), any(), any(), any())).thenReturn(unaFicha());
        when(cu190.listar(
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.anyInt(),
                        org.mockito.ArgumentMatchers.anyInt(),
                        any()))
                .thenReturn(new bo.aportaya.auditoria.dominio.GrupoDeErrores.Pagina(
                        java.util.List.of(unaFicha().grupo()), 1));
        mvc.perform(get("/plataforma/errores-de-cliente?estado=EN_CURSO")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sesiones").value(2))
                .andExpect(jsonPath("$.descartadosUltimaHora").value(7));
        mvc.perform(get("/plataforma/errores-de-cliente/{id}", ID)
                        .with(Sesiones.como("AUDITOR_INTERNO", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pasos[0]").value("abrir (main.js:1:2)"));
        mvc.perform(cambiar().with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.estado").value("EN_CURSO"));
    }

    @Test
    @DisplayName("CU-190 · sin sesion 401 y con otro permiso 403, en las tres rutas")
    void matrizNegativa() throws Exception {
        for (var pedido : java.util.List
                .<java.util.function.Supplier<
                                org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder>>
                        of(
                                () -> get("/plataforma/errores-de-cliente"),
                                () -> get("/plataforma/errores-de-cliente/{id}", ID),
                                this::cambiar)) {
            mvc.perform(pedido.get()).andExpect(status().isUnauthorized());
            mvc.perform(pedido.get().with(Sesiones.como("TESORERIA", "TABLERO_FINANCIERO_VER")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu190);
    }

    @Test
    @DisplayName("CU-190 · quien solo puede mirar no puede cambiar el estado: 403")
    void soloMirar() throws Exception {
        mvc.perform(post("/plataforma/errores-de-cliente/{id}/estado", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CAMBIO)
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu190);
    }

    @Test
    @DisplayName("CU-190 · un filtro o una nota fuera de su forma: 400")
    void filtroInvalido() throws Exception {
        mvc.perform(get("/plataforma/errores-de-cliente?limite=500")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "TABLERO_SISTEMAS_VER")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/plataforma/errores-de-cliente/{id}/estado", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CAMBIO.replace("lo estoy mirando", "x"))
                        .with(Sesiones.como("SYSTEMS_ADMIN", "INCIDENTE_GESTIONAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu190);
    }
}
