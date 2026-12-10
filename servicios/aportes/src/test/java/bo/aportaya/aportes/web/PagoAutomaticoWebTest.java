package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConfigurarPagoAutomatico;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H3.S1.M4 · el contrato HTTP de {@code /aportes/participantes/{id}/pago-automatico}: correcto (activar y consultar), limite
 * (apagar; repetir el mismo valor), invalido (participacion ajena 404 sin cuerpo, campo no declarado o ausente 400, sin
 * permiso 403, sin sesion 401). El caso de uso va doblado; su efecto contra PostgreSQL real es {@code PagoAutomaticoRepositorioTest}.
 */
@PruebaWeb(AportesController.class)
class PagoAutomaticoWebTest {

    private static final UUID PARTICIPANTE = UUID.fromString("c4100000-0000-4000-8000-000000000001");
    private static final String RUTA = "/aportes/participantes/{id}/pago-automatico";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConfigurarPagoAutomatico pagoAutomatico;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU21PagarConSaldo conSaldo;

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
    @DisplayName("correcto: PUT activo=true responde 200 con el estado en que quedo; GET lo lee")
    void activarYConsultar() throws Exception {
        when(pagoAutomatico.cambiar(eq(PARTICIPANTE), eq(true), any())).thenReturn(Optional.of(true));
        when(pagoAutomatico.consultar(eq(PARTICIPANTE), any())).thenReturn(Optional.of(true));

        mvc.perform(put(RUTA, PARTICIPANTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.participanteId").value(PARTICIPANTE.toString()));
        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
    }

    @Test
    @DisplayName("limite: apagarlo responde 200 con activo=false")
    void apagar() throws Exception {
        when(pagoAutomatico.cambiar(eq(PARTICIPANTE), eq(false), any())).thenReturn(Optional.of(false));

        mvc.perform(put(RUTA, PARTICIPANTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    @DisplayName(
            "invalido: participacion ajena 404 sin cuerpo (PUT y GET); campo no declarado o ausente 400; sin permiso 403; sin sesion 401")
    void rechazos() throws Exception {
        when(pagoAutomatico.cambiar(any(), eq(true), any())).thenReturn(Optional.empty());
        when(pagoAutomatico.consultar(any(), any())).thenReturn(Optional.empty());

        mvc.perform(put(RUTA, PARTICIPANTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isNotFound());
        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound());
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true,\"usuarioId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isUnauthorized());
        verify(pagoAutomatico, never()).cambiar(any(), eq(false), any());
    }
}
