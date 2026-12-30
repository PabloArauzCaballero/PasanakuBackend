package bo.aportaya.kyc.web;

import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.aceptarTokensDe;
import static bo.aportaya.kyc.web.TokensDeAltaDePrueba.tokenDeAltaDe;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.kyc.aplicacion.CU02PedirNivelCompleto;
import bo.aportaya.kyc.dominio.NivelCompleto;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** El pedido del nivel completo es solo del propio titular, con su sesion. */
@ConDoblesDeUsuariosApi
@PruebaWeb(
        value = UsuariosController.class,
        properties = {
            "aportaya.seguridad.pimienta=pimienta-de-prueba-no-es-la-de-produccion",
            "aportaya.seguridad.clave-huella-documento="
        })
class UsuariosNivelCompletoWebTest {

    private static final String RUTA = "/usuarios/{id}/verificacion/nivel-completo";
    private static final UUID TITULAR = Sesiones.USUARIO;
    private static final UUID OTRA = Sesiones.OTRO_USUARIO;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU02PedirNivelCompleto nivelCompleto;

    @Autowired
    private TokenDeAltaFirmado tokenDeAlta;

    @BeforeEach
    void tokens() {
        aceptarTokensDe(tokenDeAlta, TITULAR);
    }

    @Test
    @DisplayName("rechaza: sin sesion, aun con su token de alta, ni se consulta ni se pide")
    void sinSesion() throws Exception {
        mvc.perform(get(RUTA, TITULAR).header("Token-De-Alta", tokenDeAltaDe(TITULAR)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA, TITULAR)).andExpect(status().isUnauthorized());
        verifyNoInteractions(nivelCompleto);
    }

    @Test
    @DisplayName("rechaza: la sesion de otra persona es 403")
    void deOtraPersona() throws Exception {
        mvc.perform(get(RUTA, OTRA).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        mvc.perform(post(RUTA, OTRA).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        verifyNoInteractions(nivelCompleto);
    }

    @Test
    @DisplayName("correcto: el titular pide y recibe su situacion")
    void elTitularPide() throws Exception {
        when(nivelCompleto.pedir(eq(TITULAR), any()))
                .thenReturn(NivelCompleto.sinPedido(NivelCompleto.Situacion.EN_REVISION));
        mvc.perform(post(RUTA, TITULAR).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacion").value("EN_REVISION"));
        verify(nivelCompleto).pedir(eq(TITULAR), any());
    }

    @Test
    @DisplayName("invalido: apagado responde 422 AP-CU01-20")
    void apagado() throws Exception {
        when(nivelCompleto.pedir(eq(TITULAR), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(1, 20), "Todavia no se puede pedir el nivel completo."));
        mvc.perform(post(RUTA, TITULAR).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU01-20"));
    }
}
