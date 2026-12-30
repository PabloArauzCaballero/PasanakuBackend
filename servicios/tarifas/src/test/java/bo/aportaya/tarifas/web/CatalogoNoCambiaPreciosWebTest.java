package bo.aportaya.tarifas.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU34ProponerTarifario;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Los precios cambian solo por el tarifario: editar el catálogo no abre ninguna ruta que mueva uno. */
@PruebaWeb(TarifasController.class)
@org.springframework.context.annotation.Import(PropuestasWeb.class)
class CatalogoNoCambiaPreciosWebTest {

    private static final UUID ID = UUID.fromString("b7000000-0000-4000-8000-000000000003");

    private static final String PUBLICACION =
            """
            {"tarifarioBaseId":"b7000000-0000-4000-8000-000000000001","nombre":"Tarifario 2026-Q2",
             "tipoCambio":"INCREMENTO","diasPreaviso":30,
             "actaComite":"ACTA-2026-014","urlPublicacion":"https://aportaya.bo/tarifas/2026q2",
             "hashDocumento":"%s","canalAviso":"CORREO","permiteRescisionSinCosto":true}
            """
                    .formatted("ab".repeat(32));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ParametrosWeb parametrosWeb;

    @MockitoBean
    private CotizacionesDelDolarWeb cotizacionesDelDolarWeb;

    @MockitoBean
    private bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor consultarCostos;

    @MockitoBean
    private ConsultarTarifarioVigente vigentes;

    @MockitoBean
    private bo.aportaya.tarifas.aplicacion.ConsultarTarifarios historial;

    @MockitoBean
    private CU34PublicarTarifario cu34;

    @MockitoBean
    private CU34ProponerTarifario cu34Propuesta;

    @MockitoBean
    private CU35CerrarLiquidacion cu35;

    @MockitoBean
    private CU36ResolverPrecio cu36;

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/tarifas/tarifarios/propuestas",
                "/tarifas/tarifarios/propuestas/{id}/publicacion",
                "/tarifas/tarifarios/propuestas/{id}/devolucion",
                "/tarifas/tarifarios/{id}/vigencia",
                "/tarifas/parametros/{id}/versiones",
                "/tarifas/parametros/versiones/{id}/aprobacion",
                "/tarifas/parametros/versiones/{id}/rechazo",
                "/tarifas/cotizaciones-del-dolar",
                "/tarifas/cotizaciones-del-dolar/{id}/autorizacion",
                "/tarifas/cotizaciones-del-dolar/{id}/rechazo"
            })
    @DisplayName("Decisión 3 · CATALOGO_EDITAR no abre ninguna ruta que cambie un precio (403)")
    void elCatalogoNoCambiaPrecios(String ruta) throws Exception {
        mvc.perform(post(ruta, ID)
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "CATALOGO_EDITAR"))
                        .header("Idempotency-Key", ID.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoDe(ruta)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu34, cu34Propuesta, parametrosWeb, cotizacionesDelDolarWeb);
    }

    /** Un cuerpo válido por ruta: así el 403 es del permiso y no de la forma del pedido. */
    private static String cuerpoDe(String ruta) {
        if (ruta.equals("/tarifas/tarifarios/propuestas")) {
            return PUBLICACION;
        }
        if (ruta.endsWith("devolucion") || ruta.endsWith("rechazo")) {
            return "{\"motivo\":\"motivo sintetico de prueba\"}";
        }
        if (ruta.endsWith("versiones")) {
            return "{\"valor\":\"1\",\"vigenteDesde\":\"2027-01-01T00:00:00Z\",\"fuente\":\"SINTETICA\"}";
        }
        if (ruta.endsWith("cotizaciones-del-dolar")) {
            return "{\"fecha\":\"2027-01-01\",\"valor\":\"1\",\"fuenteNombre\":\"SINTETICA\","
                    + "\"fuenteUrl\":\"https://ejemplo.invalid\"}";
        }
        return "{}";
    }
}
