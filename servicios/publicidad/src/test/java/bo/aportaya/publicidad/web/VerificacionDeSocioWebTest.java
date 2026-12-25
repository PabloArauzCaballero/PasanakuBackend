package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.SesionDeCargo;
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
 * H1.S1.M9 · {@code POST /publicidad/socios-comerciales/{socioId}/verificacion}: sin SOCIO_DIRECTO_VERIFICAR es 403 (401 sin
 * sesión) y el caso de uso no se toca; un socio inexistente o que ya no está POSTULADO es una regla de negocio (422), no un 500.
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

    private static final String LLAVE = "Idempotency-Key";

    @Test
    @DisplayName(
            "403 sin SOCIO_DIRECTO_VERIFICAR (participante y rol inexistente) y 401 sin sesión; el caso de uso no se toca")
    void autorizacionNegativa() throws Exception {
        mvc.perform(post("/publicidad/socios-comerciales/{id}/verificacion", SOCIO)
                        .header(LLAVE, UUID.randomUUID().toString())
                        .with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/publicidad/socios-comerciales/{id}/verificacion", SOCIO)
                        .header(LLAVE, UUID.randomUUID().toString())
                        .with(Sesiones.como(Sesiones.ROL_SIN_NADA)))
                .andExpect(status().isForbidden());
        // Ningun cargo lo tiene (ADR-095): tampoco quien opera publicidad, que resuelve el expediente.
        mvc.perform(post("/publicidad/socios-comerciales/{id}/verificacion", SOCIO)
                        .header(LLAVE, UUID.randomUUID().toString())
                        .with(SesionDeCargo.de("OPERADOR_PUBLICIDAD")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/publicidad/socios-comerciales/{id}/verificacion", SOCIO)
                        .header(LLAVE, UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu110);
    }

    @Test
    @DisplayName("422: un socio que no existe o que ya no está POSTULADO se rechaza con el código del caso, sin 500")
    void socioNoVerificable() throws Exception {
        doThrow(new ErrorDeNegocio(CodigoError.de(110, 3), "Ese socio comercial no existe."))
                .when(cu110)
                .verificarSocio(eq(SOCIO), any());

        mvc.perform(post("/publicidad/socios-comerciales/{id}/verificacion", SOCIO)
                        .header(LLAVE, UUID.randomUUID().toString())
                        .with(Sesiones.como("BACKOFFICE", "SOCIO_DIRECTO_VERIFICAR")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU110-03"));
    }

    @Test
    @DisplayName("400: un identificador que no es UUID se rechaza antes del caso de uso")
    void identificadorInvalido() throws Exception {
        mvc.perform(post("/publicidad/socios-comerciales/no-es-uuid/verificacion")
                        .header(LLAVE, UUID.randomUUID().toString())
                        .with(Sesiones.como("BACKOFFICE", "SOCIO_DIRECTO_VERIFICAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu110);
    }
}
