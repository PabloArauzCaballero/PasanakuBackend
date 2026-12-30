package bo.aportaya.tarifas.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU34ProponerTarifario;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-34 · decision 5: Comercial solo consulta. Proponer es de Finanzas; publicar y devolver, de Contabilidad. */
@PruebaWeb(TarifasController.class)
@Import(PropuestasWeb.class)
class PropuestasDeTarifarioSeguridadWebTest {

    @MockitoBean
    private CotizacionesDelDolarWeb cotizacionesDelDolarWeb;

    private static final String PROPUESTA = "/tarifas/tarifarios/propuestas/b7100000-0000-4000-8000-000000000001";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarCostosDeProveedor consultarCostos;

    @MockitoBean
    private ConsultarTarifarioVigente vigentes;

    @MockitoBean
    private ConsultarTarifarios historial;

    @MockitoBean
    private CU34PublicarTarifario cu34;

    @MockitoBean
    private CU34ProponerTarifario cu34Propuesta;

    @MockitoBean
    private CU35CerrarLiquidacion cu35;

    @MockitoBean
    private CU36ResolverPrecio cu36;

    @MockitoBean
    private ParametrosWeb parametrosWeb;

    @Test
    @DisplayName("403: quien solo consulta o solo propone no devuelve una propuesta")
    void devolverEsDeQuienPublica() throws Exception {
        for (String permiso : new String[] {"TARIFARIO_CONSULTAR", "TARIFARIO_PROPONER", "BILLETERA_VER"}) {
            mvc.perform(post(PROPUESTA + "/devolucion")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"motivo\":\"Falta el respaldo\"}")
                            .with(Sesiones.como("COMERCIAL", permiso)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu34Propuesta);
    }

    @Test
    @DisplayName("403: quien solo consulta no publica una propuesta")
    void publicarEsDeQuienPublica() throws Exception {
        for (String permiso : new String[] {"TARIFARIO_CONSULTAR", "TARIFARIO_PROPONER"}) {
            mvc.perform(post(PROPUESTA + "/publicacion").with(Sesiones.como("COMERCIAL", permiso)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu34Propuesta);
    }

    @Test
    @DisplayName("401: sin token no se ven las propuestas; 403 sin permiso de tarifario")
    void listarPideSesionYPermiso() throws Exception {
        mvc.perform(get("/tarifas/tarifarios/propuestas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/tarifas/tarifarios/propuestas").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu34Propuesta);
    }
}
