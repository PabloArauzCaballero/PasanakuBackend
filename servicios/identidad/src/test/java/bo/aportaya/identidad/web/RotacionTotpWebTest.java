package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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

import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EnrolarTotp;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.aplicacion.RotarTotp;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * L2 · HTTP contract of the TOTP status and the TOTP rotation: the holder always comes from the token, the body cannot
 * name anyone, the new seed is never cached, and without a token nothing reaches the use case.
 */
@PruebaWeb(value = SesionController.class)
@Import(CookieDeRefresco.class)
class RotacionTotpWebTest {

    private static final UUID TITULAR = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID OTRO = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID FACTOR = UUID.fromString("f1000000-0000-4000-8000-0000000000f2");
    // SYNTHETIC seed (RFC 6238 test vector), not a real secret.
    private static final String SEMILLA = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
    private static final String ROTACION = "/sesion/factores/totp/rotacion";

    @Autowired
    private MockMvc mvc;

    // CU-194: las rutas de /sesion/correo son del mismo controlador.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo confirmarMiCorreo;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CU195RegenerarRespaldos regenerarRespaldos;

    @MockitoBean
    private RenovarSesion renovarSesion;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.CerrarSesion cerrarSesion;

    @MockitoBean
    private EnrolarTotp enrolarTotp;

    @MockitoBean
    private RotarTotp rotarTotp;

    private static RequestPostProcessor token(UUID usuario, String rol) {
        return jwt().jwt(t -> t.subject(usuario.toString())
                .claim("rol", rol)
                .claim("permisos", java.util.List.of())
                .claim("sesion_id", UUID.randomUUID().toString()));
    }

    private static String cuerpo(String codigo) {
        return "{\"codigoActual\":\"" + codigo + "\"}";
    }

    @Test
    @DisplayName("correcto: el estado del TOTP es el del titular del token, sin cache")
    void estadoDelTitular() throws Exception {
        when(enrolarTotp.confirmado(any())).thenReturn(false);

        mvc.perform(get("/sesion/factores/totp").with(token(TITULAR, "BACKOFFICE")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.confirmado").value(false));
        verify(enrolarTotp).confirmado(argThat((ContextoSesion ctx) -> TITULAR.equals(ctx.usuarioId())));
    }

    @Test
    @DisplayName("correcto: rotar devuelve 201, la semilla nueva y no-store; el titular es el del token")
    void rotarConElTitularDelToken() throws Exception {
        when(rotarTotp.iniciar(eq("287082"), any(), anyString(), anyString()))
                .thenReturn(new EnrolarTotp.Inicio(FACTOR, SEMILLA, "otpauth://totp/AportaYa:SINT?secret=" + SEMILLA));

        mvc.perform(post(ROTACION)
                        .with(token(TITULAR, "BACKOFFICE"))
                        .header("User-Agent", "agente-sintetico-cierre")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("287082")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.factorId").value(FACTOR.toString()))
                .andExpect(jsonPath("$.semilla").value(SEMILLA));
        verify(rotarTotp)
                .iniciar(
                        eq("287082"),
                        argThat((ContextoSesion ctx) -> TITULAR.equals(ctx.usuarioId())),
                        eq("127.0.0.1"),
                        eq("agente-sintetico-cierre"));
    }

    @Test
    @DisplayName("inválido: sin token, 401 en las dos operaciones y nada llega a los casos de uso")
    void sinToken() throws Exception {
        mvc.perform(get("/sesion/factores/totp")).andExpect(status().isUnauthorized());
        mvc.perform(post(ROTACION).contentType(MediaType.APPLICATION_JSON).content(cuerpo("287082")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(enrolarTotp, rotarTotp);
    }

    @Test
    @DisplayName("inválido: un rol sin permiso, 403")
    void rolSinPermiso() throws Exception {
        mvc.perform(get("/sesion/factores/totp").with(token(TITULAR, "ROL_QUE_NO_EXISTE_EN_EL_CATALOGO")))
                .andExpect(status().isForbidden());
        mvc.perform(post(ROTACION)
                        .with(token(TITULAR, "ROL_QUE_NO_EXISTE_EN_EL_CATALOGO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo("287082")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(enrolarTotp, rotarTotp);
    }

    @Test
    @DisplayName("inválido: el cuerpo no puede nombrar a otro usuario (400 AP-VAL-02)")
    void cuerpoConUsuarioRechazado() throws Exception {
        mvc.perform(post(ROTACION)
                        .with(token(TITULAR, "BACKOFFICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoActual\":\"287082\",\"usuarioId\":\"" + OTRO + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
        verifyNoInteractions(rotarTotp);
    }

    @Test
    @DisplayName("límite: un código actual que no son seis dígitos no llega al caso de uso (400)")
    void codigoMalFormado() throws Exception {
        for (String codigo : new String[] {"12345", "1234567", "12345a", ""}) {
            mvc.perform(post(ROTACION)
                            .with(token(TITULAR, "BACKOFFICE"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo(codigo)))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(rotarTotp);
    }

    @Test
    @DisplayName("inválido: los rechazos del caso de uso salen como 422 con su código del contrato")
    void rechazosDelCasoDeUso() throws Exception {
        for (int detalle : new int[] {2, 4, 5, 6, 11}) {
            String codigo = "10000" + (detalle % 10);
            when(rotarTotp.iniciar(eq(codigo), any(), anyString(), anyString()))
                    .thenThrow(new ErrorDeNegocio(CodigoError.de(4, detalle), "rechazo sintetico"));
            mvc.perform(post(ROTACION)
                            .with(token(TITULAR, "BACKOFFICE"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(cuerpo(codigo)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo")
                            .value(CodigoError.de(4, detalle).valor()));
        }
    }
}
