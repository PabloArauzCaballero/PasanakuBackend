package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.aceptarTokensDe;
import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.tokenDeAltaDe;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02ConsultarEstadoDeVerificacion;
import bo.aportaya.kyc.dominio.ExpedienteDeIdentidad;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@code GET /usuarios/{id}/verificacion}: solo su titular, sin datos personales.
 *
 * <p>H4.S3.M4: se mudo de identidad. El token de alta lo valida un doble ({@link ConDoblesDeUsuariosApi}); los casos
 * «vencido» y «forjado» los rechaza el doble como a todo token que no sea el de esa persona, y su criptografia la
 * prueba {@link TokenDeAltaFirmadoTest}. Las aserciones HTTP no cambian.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
@DisplayName("GET /usuarios/{id}/verificacion — solo su titular, sin datos personales")
class EstadoDeVerificacionWebTest {

    private static final UUID USUARIO = Sesiones.USUARIO;
    private static final UUID OTRA = Sesiones.OTRO_USUARIO;
    private static final UUID NO_EXISTE = UUID.fromString("99999999-0000-4000-8000-000000000009");
    private static final UUID VERIFICACION = UUID.fromString("dddddddd-0000-4000-8000-000000000001");
    private static final String MOTIVO = "La cara no coincide con el documento.";
    private static final List<String> LAS_CINCO =
            List.of("ANVERSO", "REVERSO", "SELFIE", "PERFIL_IZQUIERDO", "PERFIL_DERECHO");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private CU02ConsultarEstadoDeVerificacion estadoDeVerificacion;

    @Autowired
    private TokenDeAltaFirmado tokenDeAlta;

    @BeforeEach
    void tokens() {
        aceptarTokensDe(tokenDeAlta, USUARIO, OTRA);
    }

    private void existeElExpediente(String estado, String motivo, List<String> fotos) {
        when(estadoDeVerificacion.ejecutar(eq(USUARIO), any(), any()))
                .thenReturn(new ExpedienteDeIdentidad(
                        VERIFICACION,
                        USUARIO,
                        "Bruno Prueba",
                        "CI SC",
                        estado,
                        OffsetDateTime.now(),
                        null,
                        motivo,
                        fotos,
                        LocalDate.of(2030, 1, 15)));
    }

    private MockHttpServletRequestBuilder consulta(UUID enLaRuta, String token) {
        MockHttpServletRequestBuilder peticion = get("/usuarios/{id}/verificacion", enLaRuta);
        return token == null ? peticion : peticion.header("Token-De-Alta", token);
    }

    private static String cuerpoDelRechazo(ResultActions resultado) throws Exception {
        return resultado
                .andExpect(status().isForbidden())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    @DisplayName("CU-02 · 200 con el token de SU alta: quien recien se registro todavia no puede abrir sesion")
    void contestaConElTokenDelAlta() throws Exception {
        existeElExpediente("EN_REVISION", null, List.of("ANVERSO", "REVERSO"));

        mvc.perform(consulta(USUARIO, tokenDeAltaDe(USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificacionId").value(VERIFICACION.toString()))
                .andExpect(jsonPath("$.estado").value("EN_REVISION"))
                .andExpect(jsonPath("$.fechaExpiracionDocumento").value("2030-01-15"))
                .andExpect(jsonPath("$.fotos", org.hamcrest.Matchers.hasSize(2)));
        verify(estadoDeVerificacion).ejecutar(eq(USUARIO), any(), any());
    }

    @Test
    @DisplayName("CU-02 · 200 con su propia sesion, sin token de alta")
    void contestaConLaPropiaSesion() throws Exception {
        existeElExpediente("APROBADA", null, List.of("ANVERSO"));

        mvc.perform(consulta(USUARIO, null).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"));
        verify(estadoDeVerificacion).ejecutar(eq(USUARIO), any(), any());
    }

    @Test
    @DisplayName("rechaza: sin token y sin sesion no se lee nada (el UUID en la ruta no autoriza nada)")
    void sinTokenNiSesion() throws Exception {
        mvc.perform(consulta(USUARIO, null))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        verifyNoInteractions(estadoDeVerificacion);
    }

    @Test
    @DisplayName("rechaza: otra persona que conoce el UUID, con SU token, no lee el expediente ajeno")
    void tokenDeOtraPersonaNoSirveEnLaRutaAjena() throws Exception {
        mvc.perform(consulta(USUARIO, tokenDeAltaDe(OTRA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        verifyNoInteractions(estadoDeVerificacion);
    }

    @Test
    @DisplayName("rechaza: con la sesion de OTRA persona tampoco se lee el expediente del titular")
    void sesionDeOtraPersona() throws Exception {
        mvc.perform(consulta(USUARIO, null).with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(estadoDeVerificacion);
    }

    @Test
    @DisplayName("rechaza: el 403 es IDENTICO exista o no el usuario de la ruta (no revela existencia)")
    void respuestaIdenticaSiExisteONo() throws Exception {
        existeElExpediente("RECHAZADA", MOTIVO, List.of());
        String tokenDeOtra = tokenDeAltaDe(OTRA);

        JsonNode existente = json.readTree(cuerpoDelRechazo(mvc.perform(consulta(USUARIO, tokenDeOtra))));
        JsonNode inexistente = json.readTree(cuerpoDelRechazo(mvc.perform(consulta(NO_EXISTE, tokenDeOtra))));

        assertThat(existente.get("codigo")).isEqualTo(inexistente.get("codigo"));
        assertThat(existente.get("mensaje")).isEqualTo(inexistente.get("mensaje"));
        assertThat(existente.toString())
                .doesNotContain(USUARIO.toString())
                .doesNotContain(OTRA.toString())
                .doesNotContain(MOTIVO);
        verifyNoInteractions(estadoDeVerificacion);
    }

    @Test
    @DisplayName("rechaza: un token vencido no sirve, ni siquiera para su titular")
    void tokenVencido() throws Exception {
        mvc.perform(consulta(USUARIO, "token-de-alta-vencido-de-" + USUARIO)).andExpect(status().isForbidden());
        verifyNoInteractions(estadoDeVerificacion);
    }

    @Test
    @DisplayName("rechaza: un token firmado con otra clave (forjado) no sirve")
    void tokenForjado() throws Exception {
        mvc.perform(consulta(USUARIO, "token-forjado-de-" + USUARIO)).andExpect(status().isForbidden());
        verifyNoInteractions(estadoDeVerificacion);
    }

    @ParameterizedTest(name = "rechaza: token mal formado «{0}»")
    @ValueSource(strings = {"x", ".", "123.", ".abc", "no-es-un-numero.abc", "9999999999.00", "1.2.3.4"})
    void tokenMalFormado(String token) throws Exception {
        mvc.perform(consulta(USUARIO, token)).andExpect(status().isForbidden());
        verifyNoInteractions(estadoDeVerificacion);
    }

    @Test
    @DisplayName("CU-02 · la respuesta no trae nombre ni documento, solo lo minimo")
    void laRespuestaNoTraeDatosPersonales() throws Exception {
        existeElExpediente("APROBADA", null, LAS_CINCO);

        String cuerpo = mvc.perform(consulta(USUARIO, tokenDeAltaDe(USUARIO)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(cuerpo)
                .doesNotContain("nombreCompleto")
                .doesNotContain("Pablo")
                .doesNotContain("documento")
                .doesNotContain("CI SC")
                .doesNotContain("usuarioId");
    }
}
