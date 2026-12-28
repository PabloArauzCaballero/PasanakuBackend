package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.aceptarTokensDe;
import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.tokenDeAltaDe;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02ActualizarFechaExpiracion;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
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
 * {@code PUT /usuarios/{id}/documento/fecha-expiracion}: solo el titular con su sesion completa la fecha.
 *
 * <p>H4.S3.M4: se mudo de identidad con las mismas aserciones; el token de alta lo valida el doble de
 * {@link ConDoblesDeUsuariosApi}.
 */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class UsuariosFechaExpiracionWebTest {

    private static final UUID TITULAR = Sesiones.USUARIO;
    private static final UUID NO_EXISTE = UUID.fromString("99999999-0000-4000-8000-000000000009");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU02ActualizarFechaExpiracion actualizarFechaExpiracion;

    @Autowired
    private TokenDeAltaFirmado tokenDeAlta;

    @BeforeEach
    void tokens() {
        aceptarTokensDe(tokenDeAlta, TITULAR);
    }

    private ResultActions completarFecha(MockHttpServletRequestBuilder peticion) throws Exception {
        return mvc.perform(peticion.contentType(MediaType.APPLICATION_JSON)
                .content("{\"fechaExpiracionDocumento\":\"2030-01-15\"}"));
    }

    @Test
    @DisplayName("rechaza: sin sesion no se escribe la fecha del documento (401), aunque se conozca el UUID")
    void sinSesionNoEscribe() throws Exception {
        // 401 como dice el contrato: sin sesion no hay a quien atribuir la escritura.
        completarFecha(put("/usuarios/{id}/documento/fecha-expiracion", TITULAR))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(actualizarFechaExpiracion);
    }

    @Test
    @DisplayName("rechaza: el token de alta del propio titular no alcanza para cambiar la fecha (401: exige sesion)")
    void tokenDeAltaNoAlcanza() throws Exception {
        completarFecha(put("/usuarios/{id}/documento/fecha-expiracion", TITULAR)
                        .header("Token-De-Alta", tokenDeAltaDe(TITULAR)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(actualizarFechaExpiracion);
    }

    @Test
    @DisplayName("rechaza: la sesion de otra persona no cambia la fecha ajena, y la respuesta no distingue si existe")
    void otraSesionNoEscribe() throws Exception {
        completarFecha(put("/usuarios/{id}/documento/fecha-expiracion", NO_EXISTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        verifyNoInteractions(actualizarFechaExpiracion);
    }
}
