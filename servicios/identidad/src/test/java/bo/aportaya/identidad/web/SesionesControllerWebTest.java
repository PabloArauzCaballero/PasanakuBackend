package bo.aportaya.identidad.web;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code POST /sesiones} — la puerta por la que se entra al sistema.
 *
 * <p>Es el unico endpoint autenticado del producto que <b>tiene</b> que ser publico, y
 * eso lo vuelve el mas expuesto: le pega cualquiera, y lo que responde le llega a
 * cualquiera. De ahi las tres cosas que se fijan aca y en ningun otro lado.
 *
 * <p><b>Uno.</b> Un token solo sale con la sesion abierta. Emitirlo cuando todavia
 * falta el segundo factor seria una sesion completa conseguida con media credencial.
 *
 * <p><b>Dos.</b> La respuesta de un ingreso fallido no distingue entre «ese telefono no
 * existe» y «esa credencial no es». Distinguirlas convierte el ingreso en un
 * comprobador de padron.
 *
 * <p><b>Tres.</b> La credencial no vuelve nunca, ni siquiera dentro de un mensaje de
 * error.
 */
@PruebaWeb(
        value = SesionesController.class,
        properties = {
            "aportaya.acceso.intentos-maximos=5",
            "aportaya.acceso.duracion-bloqueo=PT15M",
            "aportaya.acceso.vigencia-sesion=PT8H",
        })
@org.springframework.context.annotation.Import(CookieDeRefresco.class)
class SesionesControllerWebTest {

    private static final UUID USUARIO = UUID.fromString("cccccccc-0000-4000-8000-000000000001");
    private static final UUID SESION = UUID.fromString("cccccccc-0000-4000-8000-000000000002");
    private static final String CREDENCIAL = "una-credencial-secretisima";

    private static final String CUERPO =
            """
            {
              "telefonoE164": "+59171234567",
              "credencial": "%s",
              "huellaDispositivo": "huella-de-prueba",
              "plataforma": "ANDROID"
            }
            """
                    .formatted(CREDENCIAL);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU04Autenticar cu04;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private RenovarSesion renovarSesion;

    @MockitoBean
    private CU04StepUp cu04StepUp;

    private static ResultadoDeAutenticacion abierta() {
        return abierta(false);
    }

    /** `esOperador` decide con que rol se emite el token, y con eso que ve en la base. */
    private static ResultadoDeAutenticacion abierta(boolean esOperador) {
        return ResultadoDeAutenticacion.sesionAbierta(
                USUARIO, SESION, OffsetDateTime.of(2026, 4, 1, 12, 0, 0, 0, ZoneOffset.UTC), true, esOperador);
    }

    @Test
    @DisplayName("CU-04 · 200 con la sesion abierta: sale el token y sale el identificador de sesion")
    void ingresoExitoso() throws Exception {
        when(cu04.ejecutar(any(), any())).thenReturn(abierta());
        when(emitirAcceso.ejecutar(any(), any(), any(), any(), any()))
                .thenReturn(new EmitirAcceso.Acceso("un.token.firmado", Instant.parse("2026-04-01T12:00:00Z")));
        when(renovarSesion.emitir(any(), any(), any(), any(), any()))
                .thenReturn(new RenovarSesion.Emitido(
                        "b".repeat(64), OffsetDateTime.now(ZoneOffset.UTC).plusHours(8)));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiereFactorAdicional").value(false))
                .andExpect(jsonPath("$.sesionId").value(SESION.toString()))
                .andExpect(jsonPath("$.tokenAcceso").value("un.token.firmado"));
    }

    @Test
    @DisplayName("CU-194 · con el permiso de enrolamiento la respuesta no trae token de acceso, refresh ni cookie")
    void permisoDeEnrolamientoSinToken() throws Exception {
        when(cu04.ejecutar(any(), any()))
                .thenReturn(
                        ResultadoDeAutenticacion.puedeEnrolar(new bo.aportaya.identidad.dominio.PermisoDeEnrolamiento(
                                "permiso-opaco-sintetico-0001", OffsetDateTime.parse("2026-12-25T12:10:00Z"))));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO.replace("ANDROID", "WEB")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolamiento.token").value("permiso-opaco-sintetico-0001"))
                .andExpect(jsonPath("$.tokenAcceso").doesNotExist())
                .andExpect(jsonPath("$.tokenRefresco").doesNotExist())
                .andExpect(jsonPath("$.sesionId").doesNotExist())
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        org.mockito.Mockito.verifyNoInteractions(emitirAcceso, renovarSesion);
    }

    @Test
    @DisplayName("CU-04 · la vigencia del servidor que llega al caso de uso es de ocho horas")
    void ingresoPasaTopeDeOchoHoras() throws Exception {
        when(cu04.ejecutar(any(), any())).thenReturn(abierta());
        when(emitirAcceso.ejecutar(any(), any(), any(), any(), any()))
                .thenReturn(new EmitirAcceso.Acceso("un.token.firmado", Instant.parse("2026-04-01T12:00:00Z")));
        when(renovarSesion.emitir(any(), any(), any(), any(), any()))
                .thenReturn(new RenovarSesion.Emitido(
                        "b".repeat(64), OffsetDateTime.now(ZoneOffset.UTC).plusHours(8)));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isOk());

        ArgumentCaptor<EntradaAutenticacion> entrada = ArgumentCaptor.forClass(EntradaAutenticacion.class);
        verify(cu04).ejecutar(entrada.capture(), any());
        org.assertj.core.api.Assertions.assertThat(entrada.getValue().vigenciaDeSesion())
                .isEqualTo(Duration.ofHours(8));
    }

    @Test
    @DisplayName("CU-04 · si falta el segundo factor NO se emite token")
    void sinSegundoFactorNoHayToken() throws Exception {
        when(cu04.ejecutar(any(), any())).thenReturn(ResultadoDeAutenticacion.faltaSegundoFactor(false));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-03"));

        // Lo importante no es el estado: es que el emisor no se toco. Un token emitido
        // aca seria una sesion completa con media credencial.
        verify(emitirAcceso, never()).ejecutar(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("CU-04 · si falta esperar para otro codigo, la respuesta lleva desde cuando")
    void desdeCuandoOtroCodigo() throws Exception {
        when(cu04.ejecutar(any(), any()))
                .thenReturn(ResultadoDeAutenticacion.codigoDesde(
                        CodigoError.de(4, 15), "Volve a pedirlo.", java.time.Instant.parse("2026-12-27T12:01:00Z")));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-15"))
                .andExpect(jsonPath("$.detalle.desde").value("2026-12-27T12:01:00Z"));
    }

    @Test
    @DisplayName("CU-04 · la credencial no vuelve NUNCA, ni en el error")
    void laCredencialNoVuelve() throws Exception {
        when(cu04.ejecutar(any(), any()))
                .thenReturn(
                        ResultadoDeAutenticacion.rechazado(CodigoError.de(4, 1), "No pudimos verificar esos datos."));

        String cuerpo = mvc.perform(post("/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnprocessableEntity())
                .andReturn()
                .getResponse()
                .getContentAsString();

        org.assertj.core.api.Assertions.assertThat(cuerpo)
                .doesNotContain(CREDENCIAL)
                .doesNotContain("credencial")
                .doesNotContain("huella-de-prueba");
    }

    @Test
    @DisplayName("CU-04 · el rechazo no dice si el telefono existe")
    void elRechazoNoEsUnComprobadorDePadron() throws Exception {
        when(cu04.ejecutar(any(), any()))
                .thenReturn(
                        ResultadoDeAutenticacion.rechazado(CodigoError.de(4, 1), "No pudimos verificar esos datos."));

        String cuerpo = mvc.perform(post("/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Si el mensaje cambiara segun exista o no el numero, el endpoint publico se
        // volveria una forma de averiguar quien tiene cuenta.
        org.assertj.core.api.Assertions.assertThat(cuerpo)
                .doesNotContain("no existe")
                .doesNotContain("no encontrado")
                .doesNotContain("+59171234567");
    }

    @ParameterizedTest(name = "telefono invalido: «{0}»")
    @ValueSource(strings = {"", "71234567", "+5917123456", "+591712345678", "+1555123456", "no-es-un-numero"})
    @DisplayName("CU-04 · 400: el telefono que no cumple el patron del contrato muere antes del caso de uso")
    void telefonoFueraDelPatron(String telefono) throws Exception {
        String cuerpo = CUERPO.replace("+59171234567", telefono);

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());

        // Sin esto, un patron declarado en el YAML y no aplicado por el codigo generado
        // pasaria inadvertido: la prueba diria «400» porque el caso de uso rechazo, y no
        // porque el contrato lo hizo.
        verifyNoInteractions(cu04);
    }

    @Test
    @DisplayName("CU-04 · 400: falta la huella del dispositivo, que el contrato exige")
    void faltaLaHuella() throws Exception {
        String cuerpo =
                """
                {"telefonoE164":"+59171234567","credencial":"%s","plataforma":"ANDROID"}
                """
                        .formatted(CREDENCIAL);

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu04);
    }

    @Test
    @DisplayName("CU-04 · 400: JSON corrupto en el endpoint mas expuesto no es un 500")
    void jsonCorrupto() throws Exception {
        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content("{ roto"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu04);
    }

    @Test
    @DisplayName(
            "ADR-010 · ingreso WEB: el refresh sale en una cookie HttpOnly, Secure, SameSite=Strict, solo para /api/v1/sesion")
    void ingresoWebEmiteLaCookie() throws Exception {
        when(cu04.ejecutar(any(), any())).thenReturn(abierta(true));
        when(emitirAcceso.ejecutar(any(), any(), any(), any(), any()))
                .thenReturn(new EmitirAcceso.Acceso("un.token.firmado", Instant.parse("2026-04-01T12:00:00Z")));
        when(renovarSesion.emitir(any(), any(), any(), any(), any()))
                .thenReturn(new RenovarSesion.Emitido(
                        "a".repeat(64), OffsetDateTime.now(ZoneOffset.UTC).plusHours(12)));

        mvc.perform(post("/sesiones").contentType(MediaType.APPLICATION_JSON).content(CUERPO.replace("ANDROID", "WEB")))
                .andExpect(status().isOk())
                .andExpect(header().string(
                                "Set-Cookie",
                                allOf(
                                        startsWith("aportaya_refresco=" + "a".repeat(64)),
                                        containsString("HttpOnly"),
                                        containsString("Secure"),
                                        containsString("SameSite=Strict"),
                                        containsString("Path=/api/v1/sesion"))))
                .andExpect(jsonPath("$.tokenRefresco").doesNotExist());
        verify(renovarSesion).emitir(any(), any(), any(), any(), any());
    }

    @ParameterizedTest(name = "ADR-010 · la app ({0}) recibe el refresh en el cuerpo y nunca en cookie")
    @ValueSource(strings = {"ANDROID", "IOS"})
    void ingresoAppSinCookie(String plataforma) throws Exception {
        when(cu04.ejecutar(any(), any())).thenReturn(abierta());
        when(emitirAcceso.ejecutar(any(), any(), any(), any(), any()))
                .thenReturn(new EmitirAcceso.Acceso("un.token.firmado", Instant.parse("2026-04-01T12:00:00Z")));
        when(renovarSesion.emitir(any(), any(), any(), any(), any()))
                .thenReturn(new RenovarSesion.Emitido(
                        "b".repeat(64), OffsetDateTime.now(ZoneOffset.UTC).plusHours(8)));

        mvc.perform(post("/sesiones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("ANDROID", plataforma)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenRefresco").value("b".repeat(64)))
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(renovarSesion).emitir(any(), any(), any(), any(), any());
    }
}
