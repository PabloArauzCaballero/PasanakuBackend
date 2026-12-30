package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.aceptarTokensDe;
import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.tokenDeAltaDe;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02ActualizarFechaExpiracion;
import bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente;
import bo.aportaya.kyc.aplicacion.VerificarTitularidad;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@code POST /usuarios/{id}/documentos}: solo la persona sube las fotos de SU expediente.
 *
 * <p>H4.S3.M4: se mudo de identidad. Cambios forzados por el corte, uno por uno: (1) el primer caso ya no pasa por el
 * alta de identidad para obtener el token (el alta no es de kyc): parte del token de alta de ESA persona; (2) los
 * casos «vencido» y «forjado» ya no fabrican un HMAC: el validador doblado los rechaza como a cualquier token que no
 * sea el de esa persona, y lo criptografico (vencido, otra clave, mal formado) lo prueba {@link TokenDeAltaFirmadoTest}
 * con un JWT firmado de verdad. Las aserciones sobre la respuesta HTTP no cambian.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class UsuariosSubirDocumentoWebTest {

    private static final UUID TITULAR = Sesiones.USUARIO;
    private static final UUID OTRA = Sesiones.OTRO_USUARIO;
    private static final UUID NO_EXISTE = UUID.fromString("99999999-0000-4000-8000-000000000009");
    private static final String CLAVE = "dddddddd-0000-4000-8000-0000000000ff";
    private static final byte[] FOTO = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Reloj reloj;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private CU02GuardarFotoDelExpediente guardarFoto;

    @Autowired
    private CU02ActualizarFechaExpiracion actualizarFechaExpiracion;

    @Autowired
    private VerificarTitularidad titularidad;

    @Autowired
    private TokenDeAltaFirmado tokenDeAlta;

    @BeforeEach
    void tokens() {
        aceptarTokensDe(tokenDeAlta, TITULAR, OTRA);
    }

    private void guardaBien() {
        when(guardarFoto.ejecutar(any(), any(), any(), anyLong(), any(), any()))
                .thenReturn(new ArchivoGuardado(
                        ClaveObjeto.de("local://identidad/f.jpg"), "a".repeat(64), "image/jpeg", 7));
    }

    private MockHttpServletRequestBuilder subida(UUID enLaRuta, String token) {
        MockHttpServletRequestBuilder peticion = multipart("/usuarios/{id}/documentos", enLaRuta)
                .file(new MockMultipartFile("archivo", "anverso.jpg", "image/jpeg", FOTO))
                .param("cara", "ANVERSO")
                .header("Idempotency-Key", CLAVE);
        return token == null ? peticion : peticion.header("Token-De-Alta", token);
    }

    @Test
    @DisplayName("el token de alta de SU expediente permite subir la foto de esa misma persona")
    void elTokenDelAltaPermiteSubirLoPropio() throws Exception {
        guardaBien();

        mvc.perform(subida(TITULAR, tokenDeAltaDe(TITULAR)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cara").value("ANVERSO"));
        verify(guardarFoto).ejecutar(eq(TITULAR), any(), any(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("F1.L4.M20 · una foto sobre un expediente ya resuelto responde 409 AP-CU01-08, no 422")
    void unExpedienteResueltoNoAceptaFotosEs409() throws Exception {
        when(guardarFoto.ejecutar(any(), any(), any(), anyLong(), any(), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ConflictoDeEstado(
                        bo.aportaya.plataforma.dominio.CodigoError.de(1, 8),
                        "Ese expediente ya fue resuelto: la evidencia no se reemplaza."));

        mvc.perform(subida(TITULAR, tokenDeAltaDe(TITULAR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-08"));
    }

    @Test
    @DisplayName("rechaza: otra persona que conoce el UUID, con SU token, no escribe en el expediente ajeno")
    void tokenDeOtraPersonaNoSirveEnLaRutaAjena() throws Exception {
        mvc.perform(subida(TITULAR, tokenDeAltaDe(OTRA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        verifyNoInteractions(guardarFoto);
    }

    @Test
    @DisplayName("rechaza: sin token y sin sesion no hay escritura (el UUID en la ruta no autoriza nada)")
    void sinTokenNiSesion() throws Exception {
        mvc.perform(subida(TITULAR, null)).andExpect(status().isForbidden());
        verifyNoInteractions(guardarFoto);
    }

    @Test
    @DisplayName("rechaza: con la sesion de OTRA persona tampoco se escribe en el expediente del titular")
    void sesionDeOtraPersona() throws Exception {
        mvc.perform(subida(TITULAR, null).with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(guardarFoto);
    }

    @Test
    @DisplayName("la propia sesion del titular tambien puede completar su expediente")
    void sesionDelTitular() throws Exception {
        guardaBien();
        mvc.perform(subida(TITULAR, null).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isCreated());
        verify(guardarFoto).ejecutar(eq(TITULAR), any(), any(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("rechaza: un token vencido no sirve, ni siquiera para su titular")
    void tokenVencido() throws Exception {
        // El validador real lo rechaza por exp (TokenDeAltaFirmadoTest#reclamosAjenos); aca, su doble.
        mvc.perform(subida(TITULAR, "token-de-alta-vencido-de-" + TITULAR)).andExpect(status().isForbidden());
        verifyNoInteractions(guardarFoto);
    }

    @Test
    @DisplayName("rechaza: un token firmado con otra clave (forjado) no sirve")
    void tokenForjado() throws Exception {
        // El validador real lo rechaza por firma (TokenDeAltaFirmadoTest#forjadoOMalFormado); aca, su doble.
        mvc.perform(subida(TITULAR, "token-forjado-de-" + TITULAR)).andExpect(status().isForbidden());
        verifyNoInteractions(guardarFoto);
    }

    @ParameterizedTest(name = "rechaza: token mal formado «{0}»")
    @ValueSource(strings = {"x", ".", "123.", ".abc", "no-es-un-numero.abc", "9999999999.00", "1.2.3.4"})
    void tokenMalFormado(String token) throws Exception {
        mvc.perform(subida(TITULAR, token)).andExpect(status().isForbidden());
        verifyNoInteractions(guardarFoto);
    }

    @Test
    @DisplayName("rechaza: el 403 es IDENTICO exista o no el usuario de la ruta (no revela existencia)")
    void respuestaIdenticaSiExisteONo() throws Exception {
        String tokenDeOtra = tokenDeAltaDe(OTRA);

        JsonNode existente = json.readTree(cuerpoDelRechazo(mvc.perform(subida(TITULAR, tokenDeOtra))));
        JsonNode inexistente = json.readTree(cuerpoDelRechazo(mvc.perform(subida(NO_EXISTE, tokenDeOtra))));

        assertThat(existente.get("codigo")).isEqualTo(inexistente.get("codigo"));
        assertThat(existente.get("mensaje")).isEqualTo(inexistente.get("mensaje"));
        assertThat(existente.toString()).doesNotContain(TITULAR.toString()).doesNotContain(OTRA.toString());
        verify(guardarFoto, never()).ejecutar(any(), any(), any(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("rechaza: el token de alta no es una sesion y no abre ninguna otra ruta")
    void elTokenNoEsUnaSesion() throws Exception {
        mvc.perform(post("/usuarios/{id}/titularidad/verificacion", TITULAR)
                        .header("Token-De-Alta", tokenDeAltaDe(TITULAR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreCompleto\":\"Bruno Prueba\",\"documento\":\"1234567\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(titularidad);
    }

    @Test
    @DisplayName("el titular con sesión puede completar su fecha de documento")
    void completaFechaConSesionPropia() throws Exception {
        mvc.perform(put("/usuarios/{id}/documento/fecha-expiracion", TITULAR)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaExpiracionDocumento\":\"2030-01-15\"}"))
                .andExpect(status().isNoContent());
        verify(actualizarFechaExpiracion)
                .ejecutar(eq(TITULAR), eq(LocalDate.parse("2030-01-15")), any(), eq(reloj.hoy()));
    }

    @Test
    @DisplayName("una sesión de otra persona no puede modificar la fecha del expediente")
    void otraSesionNoCompletaFecha() throws Exception {
        mvc.perform(put("/usuarios/{id}/documento/fecha-expiracion", TITULAR)
                        .with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaExpiracionDocumento\":\"2030-01-15\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(actualizarFechaExpiracion);
    }

    private static String cuerpoDelRechazo(ResultActions resultado) throws Exception {
        return resultado
                .andExpect(status().isForbidden())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }
}
