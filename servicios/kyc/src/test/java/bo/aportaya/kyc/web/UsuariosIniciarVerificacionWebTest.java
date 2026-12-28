package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.aceptarTokensDe;
import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.tokenDeAltaDe;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@code POST /usuarios/{usuarioId}/verificacion} (2026-10-17): quien abrio su cuenta sin documento lo
 * envia despues. Exige la sesion del PROPIO titular ({@code TitularDelExpediente.exigir(usuarioId, null)}):
 * ni el UUID de la ruta ni el token de alta alcanzan. Lo declara {@code PoliticaDeAcceso.AMBITO}; aca se prueba.
 *
 * <p>H4.S3.M4: se mudo de identidad con las mismas aserciones; se suma que los rechazos del caso de uso (AP-CU01-12,
 * AP-CU01-03 con su campo) salen como 422 del contrato.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class UsuariosIniciarVerificacionWebTest {

    private static final UUID TITULAR = Sesiones.USUARIO;
    private static final UUID OTRA = Sesiones.OTRO_USUARIO;
    private static final UUID NO_EXISTE = UUID.fromString("99999999-0000-4000-8000-000000000009");

    private static final String DOCUMENTO =
            "{\"tipo\":\"CI\",\"numero\":\"1234567\",\"lugarExpedicion\":\"SC\",\"fechaExpiracion\":\"2031-01-15\"}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU02IniciarVerificacion iniciarVerificacion;

    @Autowired
    private TokenDeAltaFirmado tokenDeAlta;

    @BeforeEach
    void tokens() {
        aceptarTokensDe(tokenDeAlta, TITULAR);
    }

    private ResultActions enviar(MockHttpServletRequestBuilder peticion) throws Exception {
        return mvc.perform(peticion.contentType(MediaType.APPLICATION_JSON).content(DOCUMENTO));
    }

    @Test
    @DisplayName("rechaza: sin sesion no se abre ninguna verificacion (401), aunque se conozca el UUID")
    void sinSesionNoAbre() throws Exception {
        enviar(post("/usuarios/{id}/verificacion", TITULAR)).andExpect(status().isUnauthorized());
        verifyNoInteractions(iniciarVerificacion);
    }

    @Test
    @DisplayName("rechaza: el token de alta del propio titular no alcanza (401: exige sesion)")
    void tokenDeAltaNoAlcanza() throws Exception {
        enviar(post("/usuarios/{id}/verificacion", TITULAR).header("Token-De-Alta", tokenDeAltaDe(TITULAR)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(iniciarVerificacion);
    }

    @Test
    @DisplayName("rechaza: la sesion de otra persona no abre la verificacion ajena, exista o no (403)")
    void otraSesionNoAbre() throws Exception {
        enviar(post("/usuarios/{id}/verificacion", NO_EXISTE).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        enviar(post("/usuarios/{id}/verificacion", OTRA).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(iniciarVerificacion);
    }

    @Test
    @DisplayName("correcto: el titular con su sesion abre su verificacion y recibe su id, en revision y sin fotos")
    void elTitularAbreLaSuya() throws Exception {
        UUID verificacion = UUID.fromString("abababab-0000-4000-8000-000000000001");
        when(iniciarVerificacion.ejecutar(eq(TITULAR), any(), any(), any())).thenReturn(verificacion);

        enviar(post("/usuarios/{id}/verificacion", TITULAR).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.verificacionId").value(verificacion.toString()))
                .andExpect(jsonPath("$.estado").value("EN_REVISION"));
        verify(iniciarVerificacion).ejecutar(eq(TITULAR), any(), any(), any());
    }

    @Test
    @DisplayName(
            "rechaza: verificacion ya iniciada es 422 AP-CU01-12; documento de otra cuenta, 422 AP-CU01-03 campo documento")
    void rechazosDelCasoDeUsoSonDelContrato() throws Exception {
        when(iniciarVerificacion.ejecutar(eq(TITULAR), any(), any(), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 12), "Tu verificacion ya esta en curso."))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(1, 3), "Ya hay una cuenta con ese documento.", Map.of("campo", "documento")));

        enviar(post("/usuarios/{id}/verificacion", TITULAR).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-12"));
        enviar(post("/usuarios/{id}/verificacion", TITULAR).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-03"))
                .andExpect(jsonPath("$.detalle.campo").value("documento"));
    }
}
