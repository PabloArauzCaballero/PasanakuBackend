package bo.aportaya.aportes.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU100EmitirAvisoDePagoSimulado;
import bo.aportaya.aportes.aplicacion.CU100SimularPagosDePasarela;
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

/** {@code verSimuladorDePagos} donde la pasarela simulada existe. */
@PruebaWeb({AportesController.class, PasarelaSimuladaController.class})
@ActiveProfiles("test")
class SimuladorDePagosWebTest {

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

    @MockitoBean
    private CU100EmitirAvisoDePagoSimulado avisos;

    @MockitoBean
    private CU100SimularPagosDePasarela simulacion;

    @Test
    @DisplayName("con la pasarela simulada registrada dice que si; sin RECARGA_VER 403 y sin sesion 401")
    void disponible() throws Exception {
        mvc.perform(get("/aportes/simulador-de-pagos").with(Sesiones.como("OPERADOR", "RECARGA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible").value(true));
        mvc.perform(get("/aportes/simulador-de-pagos").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/aportes/simulador-de-pagos")).andExpect(status().isUnauthorized());
    }
}
