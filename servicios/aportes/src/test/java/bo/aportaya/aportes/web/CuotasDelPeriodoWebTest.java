package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarCuotasDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * B-15 / R8-18 · {@code GET /aportes/periodos/{id}/cuotas}: el conteo de cuotas de un periodo que pide la reconciliacion de
 * {@code grupos}. Solo con la identidad de servicio de grupos (F1.L1.M07, regla 98.6); cualquier otra sesion recibe 403 y
 * sin token 401, sin llegar al caso de uso. Respuesta minima: id y conteo.
 */
@PruebaWeb(AportesController.class)
class CuotasDelPeriodoWebTest {

    private static final UUID PERIODO = UUID.fromString("e8000000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarCuotasDelPeriodo cuotas;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private PagarCuotaConfirmada pagoConSaldo;

    @MockitoBean
    private HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo calendario;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    @Test
    @DisplayName(
            "correcto · grupos con su identidad recibe 200 con el id y el conteo, y cero cuando el periodo no tiene cuotas")
    void grupos() throws Exception {
        when(cuotas.generadas(eq(PERIODO), any())).thenReturn(3, 0);

        mvc.perform(get("/aportes/periodos/{id}/cuotas", PERIODO)
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_GRUPOS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodoId").value(PERIODO.toString()))
                .andExpect(jsonPath("$.generadas").value(3));
        mvc.perform(get("/aportes/periodos/{id}/cuotas", PERIODO)
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_GRUPOS")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generadas").value(0));
    }

    @ParameterizedTest(name = "invalido · {0} con {1} pide las cuotas del periodo: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ORGANIZADOR, BILLETERA_VER",
        "PARTICIPANTE, SERVICIO_ENTREGAS",
        "PARTICIPANTE, SERVICIO_GARANTIA",
        "OPERADOR, ENTREGA_EJECUTAR"
    })
    void soloGrupos(String rol, String permiso) throws Exception {
        mvc.perform(get("/aportes/periodos/{id}/cuotas", PERIODO).with(Sesiones.como(rol, permiso)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cuotas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega al caso de uso")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get("/aportes/periodos/{id}/cuotas", PERIODO)).andExpect(status().isUnauthorized());
        mvc.perform(get("/aportes/periodos/no-es-un-uuid/cuotas")
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_GRUPOS")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cuotas);
    }
}
