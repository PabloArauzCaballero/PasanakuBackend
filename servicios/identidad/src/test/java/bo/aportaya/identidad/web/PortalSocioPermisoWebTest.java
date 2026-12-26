package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.CerrarSesion;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EnrolarTotp;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Las tres operaciones de identidad que el portal del socio llama con la sesion de un usuario de socio (rol global
 * ANUNCIANTE con PORTAL_SOCIO y SIN PARTICIPANTE): cerrar sesion («Salir») y el desafio de segundo factor del retiro
 * (abrir y verificar). Hasta ahora la guardia pedia PARTICIPANTE y el portal recibia 403.
 *
 * <p>La guardia deja pasar; lo que protege el objeto vive en el caso de uso y en el controlador (todo es del PROPIO
 * usuario del token): {@code CU04StepUp.verificar} solo lo consume su dueno (StepUpTest) y el proposito ADMIN exige rol
 * BACKOFFICE (aqui se prueba el 403). Los casos de uso son dobles. Datos SINTETICOS.
 */
@PruebaWeb(
        value = {SesionController.class, SesionesController.class},
        properties = {
            "aportaya.acceso.intentos-maximos=5",
            "aportaya.acceso.duracion-bloqueo=PT15M",
            "aportaya.acceso.vigencia-sesion=PT15M",
        })
@Import(CookieDeRefresco.class)
class PortalSocioPermisoWebTest {

    private static final UUID SESION = UUID.fromString("dddddddd-0000-4000-8000-0000000000a9");
    private static final String RETIRO = "{\"proposito\":\"RETIRO\"}";
    private static final String FACTOR = "{\"factor\":{\"tipo\":\"TOTP\",\"valor\":\"123456\"}}";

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
    private CerrarSesion cerrarSesion;

    @MockitoBean
    private EnrolarTotp enrolarTotp;

    @MockitoBean
    private bo.aportaya.identidad.aplicacion.RotarTotp rotarTotp;

    @MockitoBean
    private CU04Autenticar cu04;

    @MockitoBean
    private CU04StepUp cu04StepUp;

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder abrir(String cuerpo) {
        return post("/sesiones/desafios")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder verificar() {
        return post("/sesiones/desafios/{id}/verificacion", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(FACTOR);
    }

    @Test
    @DisplayName("Dado ANUNCIANTE con PORTAL_SOCIO (sin PARTICIPANTE) · Cuando sale · Entonces 204 y cierra SU sesion")
    void cierraSuSesion() throws Exception {
        mvc.perform(delete("/sesion").with(Sesiones.enSesion(Sesiones.USUARIO, SESION, "ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isNoContent());
        verify(cerrarSesion).ejecutar(eq(Sesiones.USUARIO), eq(SESION), any());
    }

    @Test
    @DisplayName("Dado ANUNCIANTE con PORTAL_SOCIO · Cuando abre el desafio del retiro · Entonces 201, no 403")
    void abreElDesafioDelRetiro() throws Exception {
        var desafio = UUID.fromString("cccccccc-0000-4000-8000-0000000000a1");
        when(cu04StepUp.abrir(any(), any()))
                .thenReturn(new CU04StepUp.Desafio(desafio, Instant.parse("2026-12-07T12:05:00Z")));
        mvc.perform(abrir(RETIRO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desafioId").value(desafio.toString()));
    }

    @Test
    @DisplayName("Dado ANUNCIANTE con PORTAL_SOCIO · Cuando verifica con su TOTP · Entonces 200 con la evidencia")
    void verificaElDesafio() throws Exception {
        when(cu04StepUp.verificar(any(), any(), any()))
                .thenReturn(new CU04StepUp.Evidencia(
                        "evidencia.sintetica.jwt", Instant.parse("2026-12-07T12:05:00Z"), UUID.randomUUID()));
        mvc.perform(verificar().with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidencia").value("evidencia.sintetica.jwt"));
    }

    @Test
    @DisplayName(
            "Dado ANUNCIANTE con PORTAL_SOCIO · Cuando pide una evidencia ADMIN · Entonces 403 (es de BACKOFFICE) y no abre nada")
    void laEvidenciaAdminSigueSiendoDeOperador() throws Exception {
        mvc.perform(abrir("{\"proposito\":\"ADMIN\"}").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName(
            "Dado el caso de uso que dice que el desafio no es suyo · Entonces el rechazo del dominio llega al cliente")
    void elDesafioAjenoLoRechazaElDominio() throws Exception {
        when(cu04StepUp.verificar(any(), any(), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(4, 8),
                        "Ese desafio ya se uso, vencio o no es tuyo."));
        mvc.perform(verificar().with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Matriz negativa · sin token 401 en las tres operaciones y no se toca ningun caso de uso")
    void sinTokenEs401() throws Exception {
        mvc.perform(delete("/sesion")).andExpect(status().isUnauthorized());
        mvc.perform(abrir(RETIRO)).andExpect(status().isUnauthorized());
        mvc.perform(verificar()).andExpect(status().isUnauthorized());
        verifyNoInteractions(cerrarSesion, cu04StepUp);
    }

    @Test
    @DisplayName("Matriz negativa · autenticado sin PARTICIPANTE, BACKOFFICE ni PORTAL_SOCIO: 403 en las tres")
    void sinPermisoEs403() throws Exception {
        mvc.perform(delete("/sesion").with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(abrir(RETIRO).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(verificar().with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(abrir(RETIRO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cerrarSesion, cu04StepUp);
    }
}
