package bo.aportaya.identidad.web;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** ADR-010 · {@code POST /sesion/refrescar}: publico por token de acceso, autenticado por la cookie. */
@PruebaWeb(value = SesionController.class)
@Import(CookieDeRefresco.class)
class SesionControllerWebTest {

    private static final UUID OPERADOR = UUID.fromString("dddddddd-0000-4000-8000-000000000001");
    private static final UUID SESION = UUID.fromString("dddddddd-0000-4000-8000-000000000009");
    private static final String VIEJO = "b".repeat(64);
    private static final String NUEVO = "c".repeat(64);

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
    private bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion sesion;

    // SesionController depende de EnrolarTotp desde F1.S3.M2 (enrolamiento del TOTP).
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.EnrolarTotp enrolarTotp;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.RotarTotp rotarTotp;

    @Test
    @DisplayName("con un refresh valido: 200 con el acceso nuevo, el rol, los permisos y la cookie ROTADA")
    void renueva() throws Exception {
        when(renovarSesion.renovar(eq(VIEJO), any(), any(), any()))
                .thenReturn(new RenovarSesion.Renovacion(
                        Optional.of(OPERADOR),
                        true,
                        Optional.of(new RenovarSesion.Emitido(
                                NUEVO, OffsetDateTime.now(ZoneOffset.UTC).plusHours(8))),
                        Optional.of(SESION)));
        when(emitirAcceso.ejecutar(eq(OPERADOR), eq("BACKOFFICE"), any(), isNull(), eq(SESION)))
                .thenReturn(new EmitirAcceso.Acceso(
                        "acceso.nuevo", Instant.now().plusSeconds(900), List.of("ver:cumplimiento")));

        mvc.perform(post("/sesion/refrescar").cookie(new Cookie("aportaya_refresco", VIEJO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceso").value("acceso.nuevo"))
                .andExpect(jsonPath("$.rol").value("BACKOFFICE"))
                .andExpect(jsonPath("$.permisos[0]").value("ver:cumplimiento"))
                .andExpect(header().string(
                                "Set-Cookie",
                                allOf(
                                        startsWith("aportaya_refresco=" + NUEVO),
                                        containsString("HttpOnly"),
                                        containsString("Secure"),
                                        containsString("SameSite=Strict"),
                                        containsString("Path=/api/v1/sesion"))));
    }

    @Test
    @DisplayName("sin credencial de refresco: 401 AP-SES-01 y no se emite acceso")
    void sinCookie() throws Exception {
        when(renovarSesion.renovar(isNull(), any(), any(), any()))
                .thenReturn(new RenovarSesion.Renovacion(Optional.empty(), false, Optional.empty()));

        mvc.perform(post("/sesion/refrescar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("AP-SES-01"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(emitirAcceso, never()).ejecutar(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("refresh rechazado (vencido, revocado o reusado): 401 y la cookie se borra")
    void rechazado() throws Exception {
        when(renovarSesion.renovar(eq(VIEJO), any(), any(), any()))
                .thenReturn(new RenovarSesion.Renovacion(Optional.empty(), false, Optional.empty()));

        mvc.perform(post("/sesion/refrescar").cookie(new Cookie("aportaya_refresco", VIEJO)))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        verify(emitirAcceso, never()).ejecutar(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("refresh móvil: lee y rota el token por el cuerpo sin cookie")
    void rotaRefreshMovil() throws Exception {
        when(renovarSesion.renovar(eq(VIEJO), any(), any(), any()))
                .thenReturn(new RenovarSesion.Renovacion(
                        Optional.of(OPERADOR),
                        true,
                        Optional.of(new RenovarSesion.Emitido(
                                NUEVO, OffsetDateTime.now(ZoneOffset.UTC).plusHours(8))),
                        Optional.of(SESION)));
        when(emitirAcceso.ejecutar(eq(OPERADOR), eq("BACKOFFICE"), any(), isNull(), eq(SESION)))
                .thenReturn(new EmitirAcceso.Acceso(
                        "acceso.nuevo", Instant.now().plusSeconds(900), List.of("ver:cumplimiento")));

        mvc.perform(post("/sesion/refrescar")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"refresco\":\"" + VIEJO + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceso").value("acceso.nuevo"))
                .andExpect(jsonPath("$.refresco").value(NUEVO))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    @DisplayName("cerrar sesión: el ID sale del JWT y responde 204 idempotente")
    void cierraSesionActual() throws Exception {
        when(sesion.actual())
                .thenReturn(bo.aportaya.plataforma.dominio.ContextoSesion.de(
                        OPERADOR,
                        "PARTICIPANTE",
                        new bo.aportaya.plataforma.dominio.Traza(
                                UUID.randomUUID().toString())));
        when(sesion.idDeLaSesion()).thenReturn(SESION);

        mvc.perform(delete("/sesion")
                        .cookie(new Cookie("aportaya_refresco", VIEJO))
                        .with(jwt().jwt(token -> token.subject(OPERADOR.toString())
                                .claim("rol", "PARTICIPANTE")
                                .claim("sesion_id", SESION.toString()))))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        verify(cerrarSesion).ejecutar(eq(OPERADOR), eq(SESION), any());
    }

    @Test
    @DisplayName("el operador también puede cerrar su propia sesión")
    void cierraSesionDeOperador() throws Exception {
        when(sesion.actual())
                .thenReturn(bo.aportaya.plataforma.dominio.ContextoSesion.de(
                        OPERADOR,
                        "BACKOFFICE",
                        new bo.aportaya.plataforma.dominio.Traza(
                                UUID.randomUUID().toString())));
        when(sesion.idDeLaSesion()).thenReturn(SESION);

        mvc.perform(delete("/sesion").with(jwt().jwt(token -> token.subject(OPERADOR.toString())
                        .claim("rol", "BACKOFFICE")
                        .claim("sesion_id", SESION.toString()))))
                .andExpect(status().isNoContent())
                .andExpect(header().doesNotExist("Set-Cookie"));
        verify(cerrarSesion).ejecutar(eq(OPERADOR), eq(SESION), any());
    }
}
