package bo.aportaya.identidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU195RegenerarRespaldos;
import bo.aportaya.identidad.aplicacion.CerrarSesion;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.EnrolarTotp;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.aplicacion.RotarTotp;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-194 y CU-195 · Quien puede tocar el autenticador (que el permiso no abre nada: ArranquePermisoDeEnrolamientoTest). */
@PruebaWeb(value = SesionController.class)
@Import(CookieDeRefresco.class)
class AccesoDeOperadorWebTest {

    private static final UUID TITULAR = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String CODIGO = "{\"codigo\":\"123456\"}";

    @Autowired
    private MockMvc mvc;

    // CU-194: las rutas de /sesion/correo son del mismo controlador.
    @MockitoBean
    private bo.aportaya.identidad.aplicacion.ConfirmarMiCorreo confirmarMiCorreo;

    @MockitoBean
    private RenovarSesion renovarSesion;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private CerrarSesion cerrarSesion;

    @MockitoBean
    private EnrolarTotp enrolarTotp;

    @MockitoBean
    private RotarTotp rotarTotp;

    @MockitoBean
    private CU195RegenerarRespaldos regenerar;

    private static RequestPostProcessor token(String rol) {
        return jwt().jwt(t -> t.subject(TITULAR.toString())
                .claim("rol", rol)
                .claim("permisos", List.of())
                .claim("sesion_id", UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "CU-195 · regenerar: 201 sin cache para el personal, 403 para un participante o un socio, 401 sin token")
    void regenerar() throws Exception {
        when(regenerar.ejecutar(eq("123456"), any(), anyString(), anyString())).thenReturn(List.of("AAAA-BBBB"));
        for (String rol : List.of("BACKOFFICE", "OPERADOR")) {
            mvc.perform(post("/sesion/factores/respaldo")
                            .with(token(rol))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CODIGO))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                    .andExpect(jsonPath("$.codigos[0]").value("AAAA-BBBB"));
        }
        for (String rol : List.of("PARTICIPANTE", "PORTAL_SOCIO")) {
            mvc.perform(post("/sesion/factores/respaldo")
                            .with(token(rol))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CODIGO))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/sesion/factores/respaldo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CODIGO))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CU-195 · un codigo de respaldo no pasa la forma de «regenerar» ni la de «rotar» (400)")
    void formaDelCodigo() throws Exception {
        String respaldo = "0011-AAAA-BBBB-CCCC-DDDD-EEEE";
        mvc.perform(post("/sesion/factores/respaldo")
                        .with(token("BACKOFFICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"" + respaldo + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(regenerar);
        mvc.perform(post("/sesion/factores/totp/rotacion")
                        .with(token("BACKOFFICE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigoActual\":\"" + respaldo + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(rotarTotp);
    }

    @Test
    @DisplayName(
            "CU-194 · un operador de un rol comercial o ejecutivo (sesion OPERADOR) tambien consulta y activa el suyo")
    void operadorSinDatosAjenos() throws Exception {
        when(enrolarTotp.confirmado(any())).thenReturn(true);
        when(regenerar.disponibles(any())).thenReturn(7);
        mvc.perform(get("/sesion/factores/totp").with(token("OPERADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmado").value(true))
                .andExpect(jsonPath("$.codigosDeRespaldoDisponibles").value(7));
    }
}
