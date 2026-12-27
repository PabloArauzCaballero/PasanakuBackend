package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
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
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** D-2 · quien puede crear una campana: el permiso de la pantalla es el del servidor. */
@PruebaWeb(PublicidadController.class)
@MockitoBean(
        types = {
            CU113EntregarAnuncio.class,
            CU114LiquidarPublicidad.class,
            bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes.class,
            CU138ConsultarCatalogoDeAliados.class,
            ConsultarListadosDePublicidad.class,
            PropiedadDeAnunciante.class
        })
class PermisosDeCampanasWebTest {

    private static final UUID CAMPANA = UUID.fromString("a2000000-0000-4000-8000-0000000000e1");
    private static final String CLAVE = "a2000000-0000-4000-8000-0000000000e2";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU110AltaDeAnunciante cu110;

    @MockitoBean
    private CU111CrearCampana cu111;

    @MockitoBean
    private CU112ModerarPieza cu112;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.CU114CorregirFactura correccionDeFactura;

    @Test
    @DisplayName(
            "CU-111 · quien gestiona anunciantes desde backoffice crea la campaña con el permiso que ve en pantalla")
    void backofficeCrea() throws Exception {
        when(cu111.crear(any(), any()))
                .thenReturn(new CU111CrearCampana.Salida(CAMPANA, "EN_REVISION", new BigDecimal("100.00")));

        crearComo("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("EN_REVISION"));
        crearComo("ADMIN_PLATAFORMA", "PUBLICIDAD_ADMINISTRAR").andExpect(status().isCreated());
    }

    @Test
    @DisplayName("CU-110 · administrar publicidad no da de alta anunciantes ni socios comerciales")
    void administrarNoEsDarDeAlta() throws Exception {
        for (String ruta : java.util.List.of("/publicidad/anunciantes", "/publicidad/socios-comerciales")) {
            mvc.perform(post(ruta)
                            .with(Sesiones.como("ADMIN_PLATAFORMA", "PUBLICIDAD_ADMINISTRAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu110);
    }

    @Test
    @DisplayName("D-2 · administrar publicidad no aprueba ni rechaza campañas, ni modera piezas")
    void administrarNoEsAprobarNiModerar() throws Exception {
        for (String ruta : java.util.List.of(
                "/publicidad/campanas/" + CAMPANA + "/aprobacion",
                "/publicidad/campanas/" + CAMPANA + "/rechazo",
                "/publicidad/piezas-creativas/" + CAMPANA + "/revision")) {
            mvc.perform(post(ruta)
                            .with(Sesiones.como("ADMIN_PLATAFORMA", "PUBLICIDAD_ADMINISTRAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu111, cu112);
    }

    @Test
    @DisplayName("CU-111 · aprobar o moderar no alcanza para crear una campaña")
    void aprobarNoEsCrear() throws Exception {
        crearComo("APROBADOR_PUBLICIDAD", "PUBLICIDAD_APROBAR_CAMPANA").andExpect(status().isForbidden());
        crearComo("MODERADOR_CONTENIDO", "PUBLICIDAD_MODERAR").andExpect(status().isForbidden());
        verifyNoInteractions(cu111);
    }

    private org.springframework.test.web.servlet.ResultActions crearComo(String rol, String permiso) throws Exception {
        return mvc.perform(
                post("/publicidad/campanas")
                        .with(Sesiones.como(rol, permiso))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                        {"cuentaPublicitariaId":"a2000000-0000-4000-8000-000000000001","nombre":"C","objetivo":"TRAFICO",
                         "presupuestoTotal":"100.00","moneda":"BOB","fechaInicio":"2026-12-10T00:00:00Z",
                         "conjuntos":[{"segmentoAudienciaId":"a2000000-0000-4000-8000-000000000002",
                           "espacioPublicitarioId":"a2000000-0000-4000-8000-000000000002","nombre":"c",
                           "presupuestoDiario":"10.00","pujaMaxima":"1.00","modeloPuja":"CPM"}]}"""));
    }
}
