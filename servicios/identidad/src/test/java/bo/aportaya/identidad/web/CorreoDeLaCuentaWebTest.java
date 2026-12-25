package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-194 · el contrato HTTP de {@code /sesion/correo}: la cuenta sale del token y nadie puede nombrar otra. */
@PruebaWeb(value = SesionController.class)
@Import(CookieDeRefresco.class)
class CorreoDeLaCuentaWebTest {

    private static final UUID OPERADOR = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID PEDIDO = UUID.fromString("c1000000-0000-4000-8000-0000000000c1");
    private static final String CUERPO = "{\"verificacionId\":\"" + PEDIDO + "\",\"codigo\":\"123456\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConfirmarMiCorreo correo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU195RegenerarRespaldos cU195RegenerarRespaldos;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.RenovarSesion renovarSesion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EmitirAcceso emitirAcceso;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CerrarSesion cerrarSesion;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EnrolarTotp enrolarTotp;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.RotarTotp rotarTotp;

    private static RequestPostProcessor token(String rol) {
        return jwt().jwt(t -> t.subject(OPERADOR.toString())
                .claim("rol", rol)
                .claim("permisos", List.of())
                .claim("sesion_id", UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("correcto: consulta, pide el codigo y confirma, siempre sobre la cuenta del token")
    void recorrido() throws Exception {
        when(correo.estado(any())).thenReturn(new ConfirmarMiCorreo.Estado(false, Optional.of("o***@ejemplo.test")));
        when(correo.enviarCodigo(any(), any(), any(), any()))
                .thenReturn(new VerificacionCorreoRepositorio.Solicitada(
                        PEDIDO, "o***@ejemplo.test", OffsetDateTime.parse("2026-12-25T12:10:00Z")));
        when(correo.confirmar(eq(PEDIDO), eq("123456"), any(), any(), any()))
                .thenReturn(new ConfirmarMiCorreo.Estado(true, Optional.of("o***@ejemplo.test")));

        mvc.perform(get("/sesion/correo").with(token("BACKOFFICE")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.confirmado").value(false))
                .andExpect(jsonPath("$.destinoEnmascarado").value("o***@ejemplo.test"));
        mvc.perform(post("/sesion/correo/codigo")
                        .with(token("BACKOFFICE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.verificacionId").value(PEDIDO.toString()));
        mvc.perform(post("/sesion/correo/confirmacion")
                        .with(token("BACKOFFICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmado").value(true));

        verify(correo).estado(argThat((ContextoSesion c) -> OPERADOR.equals(c.usuarioId())));
        verify(correo).enviarCodigo(any(), any(), any(), argThat((ContextoSesion c) -> OPERADOR.equals(c.usuarioId())));
    }

    @Test
    @DisplayName("invalido: sin token 401; un participante 403; nada llega al caso de uso")
    void sinPermiso() throws Exception {
        mvc.perform(get("/sesion/correo")).andExpect(status().isUnauthorized());
        for (var pedido : List.of(
                get("/sesion/correo"),
                post("/sesion/correo/codigo")
                        .header("Idempotency-Key", UUID.randomUUID().toString()),
                post("/sesion/correo/confirmacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))) {
            mvc.perform(pedido.with(token("PARTICIPANTE"))).andExpect(status().isForbidden());
        }
        verifyNoInteractions(correo);
    }

    @Test
    @DisplayName("limite: el cuerpo no puede nombrar otra cuenta ni otro correo, y el codigo son seis digitos")
    void cuerpoInvalido() throws Exception {
        for (String cuerpo : List.of(
                CUERPO.replace("}", ",\"usuarioId\":\"" + PEDIDO + "\"}"),
                CUERPO.replace("}", ",\"correo\":\"otra@ejemplo.test\"}"),
                CUERPO.replace("123456", "12345"),
                CUERPO.replace("123456", "12345a"))) {
            mvc.perform(post("/sesion/correo/confirmacion")
                            .with(token("BACKOFFICE"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(correo);
    }

    @Test
    @DisplayName("invalido: el correo que no sale y el codigo equivocado son 422 con su codigo estable")
    void rechazos() throws Exception {
        when(correo.enviarCodigo(any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 7), "No pudimos enviar el correo."));
        when(correo.confirmar(any(), any(), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo no es correcto."));

        mvc.perform(post("/sesion/correo/codigo")
                        .with(token("BACKOFFICE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-07"));
        mvc.perform(post("/sesion/correo/confirmacion")
                        .with(token("BACKOFFICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-09"));
    }
}
