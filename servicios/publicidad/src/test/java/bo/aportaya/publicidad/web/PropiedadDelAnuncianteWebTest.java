package bo.aportaya.publicidad.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * D8-B (Pablo, 2026-12-10): un usuario ANUNCIANTE opera SOLO lo suyo. Sobre lo de otro, 403 y el caso de uso no se
 * entera. Aqui la propiedad esta doblada (lanza {@link AccessDeniedException}); contra PostgreSQL real la prueba
 * {@code AutorizacionNegativaTest}. Las siete operaciones de campana, pieza, entrega, clic, conversion y consumo.
 */
@PruebaWeb(PublicidadController.class)
class PropiedadDelAnuncianteWebTest {

    private static final String CLAVE = "a2000000-0000-4000-8000-0000000000ff";
    private static final String CUERPO_CAMPANA =
            """
            {"cuentaPublicitariaId":"a2000000-0000-4000-8000-000000000001","nombre":"Mia","objetivo":"VISIBILIDAD_MARCA",
             "presupuestoTotal":"100.00","moneda":"BOB","fechaInicio":"2026-12-10T00:00:00Z",
             "conjuntos":[{"segmentoAudienciaId":"a2000000-0000-4000-8000-000000000002",
               "espacioPublicitarioId":"a2000000-0000-4000-8000-000000000002","nombre":"c",
               "presupuestoDiario":"10.00","pujaMaxima":"1.00","modeloPuja":"CPM"}]}""";
    private static final String CUERPO_PIEZA =
            """
            {"anuncianteId":"a2000000-0000-4000-8000-000000000001","titulo":"t","texto":"x",
             "urlRecurso":"https://cdn.aportaya.bo/p.png","tipoRecurso":"IMAGEN"}""";
    private static final String CUERPO_ANUNCIO =
            """
            {"conjuntoAnunciosId":"a2000000-0000-4000-8000-000000000002",
             "piezaCreativaId":"a2000000-0000-4000-8000-000000000003"}""";
    private static final String CUERPO_CONVERSION =
            """
            {"clicId":"a2000000-0000-4000-8000-000000000004","tipo":"REGISTRO"}""";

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
    private bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad listados;

    @MockitoBean
    private bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados catalogo;

    @MockitoBean
    private PropiedadDeAnunciante propiedad;

    static Stream<Arguments> operaciones() {
        return Stream.of(
                Arguments.of("crearCampana", HttpMethod.POST, "/publicidad/campanas", CUERPO_CAMPANA),
                Arguments.of("subirPiezaCreativa", HttpMethod.POST, "/publicidad/piezas-creativas", CUERPO_PIEZA),
                Arguments.of("programarAnuncio", HttpMethod.POST, "/publicidad/anuncios", CUERPO_ANUNCIO),
                Arguments.of(
                        "entregarAnuncio",
                        HttpMethod.POST,
                        "/publicidad/espacios/a2000000-0000-4000-8000-000000000002/entrega",
                        "{}"),
                Arguments.of(
                        "registrarClic",
                        HttpMethod.POST,
                        "/publicidad/impresiones/a2000000-0000-4000-8000-000000000004/clic",
                        null),
                Arguments.of("registrarConversion", HttpMethod.POST, "/publicidad/conversiones", CUERPO_CONVERSION),
                Arguments.of(
                        "consumoDelPeriodo",
                        HttpMethod.GET,
                        "/publicidad/cuentas/a2000000-0000-4000-8000-000000000001/consumo?periodo=2026-02",
                        null));
    }

    @ParameterizedTest(name = "{0} · anunciante sobre lo ajeno: 403")
    @MethodSource("operaciones")
    void sobreLoAjeno(String operacion, HttpMethod metodo, String ruta, String cuerpo) throws Exception {
        var ajeno = new AccessDeniedException("ajeno");
        doThrow(ajeno).when(propiedad).exigirBackoffice(any());
        doThrow(ajeno).when(propiedad).exigirCuenta(any(), any(), any());
        doThrow(ajeno).when(propiedad).exigirAnunciante(any(), any(), any());
        doThrow(ajeno).when(propiedad).exigirConjunto(any(), any(), any());
        doThrow(ajeno).when(propiedad).exigirImpresion(any(), any(), any());
        doThrow(ajeno).when(propiedad).exigirClic(any(), any(), any());

        var peticion = request(metodo, ruta)
                .with(Sesiones.como("ANUNCIANTE", "PUBLICIDAD_CAMPANA_GESTIONAR"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON);
        if (cuerpo != null) {
            peticion = peticion.content(cuerpo);
        }
        mvc.perform(peticion).andExpect(status().isForbidden());
        verifyNoInteractions(cu111, cu112, cu113, cu114);
    }
}
