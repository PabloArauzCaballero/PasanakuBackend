package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Backoffice H4.B.M3 · {@code GET /publicidad/socios-comerciales/{socioId}}: permiso, 200, 404 y respuesta mínima. */
@PruebaWeb(PublicidadController.class)
class ConsultaDeSocioWebTest {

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
    bo.aportaya.publicidad.aplicacion.CU114CorregirFactura correccionDeFactura;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes pendientes;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante propiedad;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad listados;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados catalogo;

    @Test
    @DisplayName("200: PUBLICIDAD_ANUNCIANTES consulta un socio y solo ve su id y su estado")
    void existe() throws Exception {
        when(cu110.estadoDelSocio(eq(SOCIO), any())).thenReturn(Optional.of("POSTULADO"));

        mvc.perform(get("/publicidad/socios-comerciales/{id}", SOCIO)
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.socioComercialId").value(SOCIO.toString()))
                .andExpect(jsonPath("$.estado").value("POSTULADO"))
                .andExpect(jsonPath("$.numeroDocumento").doesNotExist())
                .andExpect(jsonPath("$.emailContacto").doesNotExist());
    }

    @Test
    @DisplayName("404: un socio que no existe no da más detalle que ese")
    void noExiste() throws Exception {
        when(cu110.estadoDelSocio(any(), any())).thenReturn(Optional.empty());

        mvc.perform(get("/publicidad/socios-comerciales/{id}", UUID.randomUUID())
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName(
            "403 sin PUBLICIDAD_ANUNCIANTES (participante y rol inexistente) y 401 sin sesión; el caso de uso no se toca")
    void autorizacionNegativa() throws Exception {
        mvc.perform(get("/publicidad/socios-comerciales/{id}", SOCIO).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/publicidad/socios-comerciales/{id}", SOCIO).with(Sesiones.como(Sesiones.ROL_SIN_NADA)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/publicidad/socios-comerciales/{id}", SOCIO)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu110);
    }

    @Test
    @DisplayName("400: un identificador que no es UUID se rechaza antes del caso de uso")
    void identificadorInvalido() throws Exception {
        mvc.perform(get("/publicidad/socios-comerciales/no-es-uuid")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu110);
    }
}
