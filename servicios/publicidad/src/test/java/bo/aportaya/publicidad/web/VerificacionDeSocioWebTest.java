package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H1.S1.M2 (BOLA) · {@code POST /publicidad/socios-comerciales/{socioId}/verificacion}. Verificar un socio es un acto de
 * Operaciones, no del socio ni de quien lo representa: el representante de ESE socio (rol ANUNCIANTE) y cualquier otro rol
 * reciben 403 y el caso de uso NO se toca, de modo que nadie se verifica a si mismo. Un socio inexistente es 404 y uno que no
 * esta POSTULADO se rechaza sin volver a verificarlo.
 */
@PruebaWeb(PublicidadController.class)
class VerificacionDeSocioWebTest {

    private static final UUID SOCIO = UUID.fromString("a3000000-0000-4000-8000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU110AltaDeAnunciante cu110;

    @MockitoBean
    private CU111CrearCampana cu111;

    @MockitoBean
    private CU112ModerarPieza cu112;

    @MockitoBean
    private CU113EntregarAnuncio cu113;

    @MockitoBean
    private CU114LiquidarPublicidad cu114;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad listados;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados catalogo;

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder verificar(UUID socio) {
        return post("/publicidad/socios-comerciales/{id}/verificacion", socio)
                .header("Idempotency-Key", UUID.randomUUID().toString());
    }

    @Test
    @DisplayName("correcto · 200: Operaciones verifica un socio POSTULADO y la respuesta solo trae su id y su estado")
    void operacionesVerifica() throws Exception {
        when(cu110.verificarSocio(eq(SOCIO), any())).thenReturn(true);

        mvc.perform(verificar(SOCIO).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.socioComercialId").value(SOCIO.toString()))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.numeroDocumento").doesNotExist());
    }

    @Test
    @DisplayName(
            "socioAjeno · 403 al representante del socio, a otros roles y a otro permiso; 401 sin sesion; el caso de uso no se toca")
    void socioAjeno() throws Exception {
        // El representante del propio socio (rol ANUNCIANTE) no se verifica a si mismo.
        mvc.perform(verificar(SOCIO).with(Sesiones.como("ANUNCIANTE"))).andExpect(status().isForbidden());
        mvc.perform(verificar(SOCIO).with(Sesiones.como("PARTICIPANTE"))).andExpect(status().isForbidden());
        mvc.perform(verificar(SOCIO).with(Sesiones.como(Sesiones.ROL_SIN_NADA))).andExpect(status().isForbidden());
        // Otro permiso de publicidad tampoco: la verificacion se separa de aprobar y moderar (segregacion de
        // funciones).
        mvc.perform(verificar(SOCIO).with(Sesiones.como("MODERADOR_CONTENIDO", "PUBLICIDAD_MODERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(verificar(SOCIO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu110);
    }

    @Test
    @DisplayName("limite · un socio que no existe o que ya no esta POSTULADO se rechaza (4xx) y no se afirma ACTIVO")
    void noExisteOYaVerificado() throws Exception {
        doThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(110, 3), "Ese socio comercial no existe."))
                .when(cu110)
                .verificarSocio(any(), any());

        mvc.perform(verificar(UUID.randomUUID()).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.estado").doesNotExist());
    }

    @Test
    @DisplayName("invalido · 400: un identificador que no es UUID se rechaza antes del caso de uso")
    void identificadorInvalido() throws Exception {
        mvc.perform(post("/publicidad/socios-comerciales/no-es-uuid/verificacion")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu110);
    }
}
