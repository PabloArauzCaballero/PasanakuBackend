package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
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
 * H3.S1.M4 · el contrato HTTP de encender, apagar y consultar el pago automatico de la cuota: 200 con la preferencia, 404 sin
 * cuerpo para la participacion de otra persona (BOLA), 400 con un campo no declarado, 401 sin token y 403 sin permiso. El caso
 * de uso esta mockeado: la pertenencia y la escritura contra PostgreSQL las prueba {@code CU21PagoAutomaticoDeLaPersonaTest}.
 */
@PruebaWeb(AportesController.class)
class PagoAutomaticoWebTest {

    private static final UUID PARTICIPANTE = UUID.fromString("a3140000-0000-4000-8000-000000000001");
    private static final String RUTA = "/aportes/participantes/{id}/pago-automatico";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PagoAutomaticoDeLaPersona preferencia;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo generarObligaciones;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU21PagarConSaldo pagoConSaldo;

    @Test
    @DisplayName("200: la titular enciende el pago automatico y la respuesta dice lo que quedo guardado")
    void titularEnciende() throws Exception {
        when(preferencia.fijar(eq(PARTICIPANTE), eq(true), any())).thenReturn(Optional.of(true));

        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participanteId").value(PARTICIPANTE.toString()))
                .andExpect(jsonPath("$.activo").value(true));
        verify(preferencia).fijar(eq(PARTICIPANTE), eq(true), any());
    }

    @Test
    @DisplayName("200: la titular consulta su preferencia")
    void titularConsulta() throws Exception {
        when(preferencia.ver(eq(PARTICIPANTE), any())).thenReturn(Optional.of(false));

        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.disponible").value(false));
    }

    @Test
    @DisplayName("422 AP-CU21-16: no se enciende mientras no cobre, y el mensaje dice que la cuota no se paga sola")
    void noDisponible() throws Exception {
        when(preferencia.fijar(eq(PARTICIPANTE), eq(true), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(21, 16), "Tu cuota no se cobra sola."));

        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU21-16"));
    }

    @Test
    @DisplayName("404 sin cuerpo: otro usuario no puede encender ni consultar la participacion ajena (BOLA)")
    void participacionAjena() throws Exception {
        when(preferencia.fijar(eq(PARTICIPANTE), eq(true), any())).thenReturn(Optional.empty());
        when(preferencia.ver(eq(PARTICIPANTE), any())).thenReturn(Optional.empty());

        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}")
                        .with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("400: un campo no declarado o un cuerpo sin `activo` se rechaza sin llegar al caso de uso")
    void cuerpoInvalido() throws Exception {
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true,\"monto\":\"1.00\"}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isBadRequest());
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(preferencia);
    }

    @Test
    @DisplayName("401 sin token y 403 sin el permiso (BILLETERA_OPERAR para escribir, BILLETERA_VER para leer)")
    void sinSesionNiPermiso() throws Exception {
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}")
                        .with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        mvc.perform(get(RUTA, PARTICIPANTE)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        verifyNoInteractions(preferencia);
    }

    @Test
    @DisplayName(
            "CU-134: con la cuenta suspendida se consulta y se apaga; encenderlo es 403 AP-SEG-02 y no llega al caso de uso")
    void sesionRestringida() throws Exception {
        when(preferencia.ver(eq(PARTICIPANTE), any())).thenReturn(Optional.of(true));
        when(preferencia.fijar(eq(PARTICIPANTE), eq(false), any())).thenReturn(Optional.of(false));

        mvc.perform(get(RUTA, PARTICIPANTE).with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}")
                        .with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
        mvc.perform(put(RUTA, PARTICIPANTE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":true}")
                        .with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-02"));
        verify(preferencia, org.mockito.Mockito.never()).fijar(any(), eq(true), any());
    }
}
