package bo.aportaya.tarifas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import bo.aportaya.tarifas.dominio.SegmentoAplicable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-36 en el borde: que segmento le corresponde a este usuario, y por que. */
@PruebaWeb(TarifasController.class)
@MockitoBean(
        types = {
            ParametrosWeb.class,
            PropuestasWeb.class,
            ConsultarCostosDeProveedor.class,
            ConsultarTarifarioVigente.class,
            ConsultarTarifarios.class,
            CU34PublicarTarifario.class,
            CU34ProponerTarifario.class,
            CU35CerrarLiquidacion.class,
        })
class ResolverPrecioWebTest {

    @MockitoBean
    private CotizacionesDelDolarWeb cotizacionesDelDolarWeb;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU36ResolverPrecio cu36;

    @Test
    @DisplayName("CU-36 · 200 con el segmento elegido y el MOTIVO de la elección")
    void segmentoConMotivo() throws Exception {
        when(cu36.resolver(any(), any()))
                .thenReturn(new SegmentoAplicable.Eleccion("ANTIGUEDAD_12M", "12 meses sin mora", true));

        mvc.perform(post("/tarifas/precios/resolver")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hechos\":{\"mesesSinMora\":12}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("ANTIGUEDAD_12M"))
                // El motivo es lo que le explica al usuario por que le toca ese
                // precio. Sin el, un descuento parece arbitrario y su ausencia
                // tambien.
                .andExpect(jsonPath("$.motivo").value("12 meses sin mora"))
                .andExpect(jsonPath("$.evaluable").value(true));
    }

    @Test
    @DisplayName("CU-36 · quien no califica recibe el motivo, no un campo vacío")
    void sinSegmentoTambienHayMotivo() throws Exception {
        when(cu36.resolver(any(), any())).thenReturn(SegmentoAplicable.NINGUNO);

        mvc.perform(post("/tarifas/precios/resolver")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hechos\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").doesNotExist())
                .andExpect(jsonPath("$.motivo").value("No califica para ningun beneficio"));
    }
}
