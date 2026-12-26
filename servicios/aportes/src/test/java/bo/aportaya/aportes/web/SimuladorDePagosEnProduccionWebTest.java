package bo.aportaya.aportes.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** {@code verSimuladorDePagos} en produccion: contesta 200 y dice que no, en vez de un 404 en la consola de cada operador. */
@PruebaWeb({AportesController.class, PasarelaSimuladaController.class})
@ActiveProfiles("production")
class SimuladorDePagosEnProduccionWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private PagarCuotaConfirmada conSaldo;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo calendario;

    @MockitoBean
    private HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    @Test
    @DisplayName("en production contesta 200 con disponible falso, aunque se pida con todos los permisos")
    void noDisponible() throws Exception {
        mvc.perform(get("/aportes/simulador-de-pagos")
                        .with(Sesiones.como("ADMIN_PLATAFORMA", "ADMIN_PLATAFORMA", "RECARGA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible").value(false));
    }
}
