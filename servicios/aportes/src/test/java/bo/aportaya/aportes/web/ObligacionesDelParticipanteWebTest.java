package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * B-39 · el contrato HTTP de la lectura de obligaciones de quien paga: 200 con el saldo exacto y su moneda, 404 para lo
 * ajeno (sin cuerpo), 401 sin token, 403 sin BILLETERA_VER, 400 para un limite o un cursor invalidos. El caso de uso
 * esta mockeado: la pertenencia y la lectura contra PostgreSQL con el rol real las prueba
 * {@code CU21ObligacionesDelParticipanteTest}.
 */
@PruebaWeb(AportesController.class)
class ObligacionesDelParticipanteWebTest {

    private static final UUID OBLIGACION = UUID.fromString("b3900000-0000-4000-8000-000000000001");
    private static final UUID PARTICIPANTE = UUID.fromString("b3900000-0000-4000-8000-000000000002");
    private static final UUID GRUPO = UUID.fromString("b3900000-0000-4000-8000-000000000003");
    private static final UUID PERIODO = UUID.fromString("b3900000-0000-4000-8000-000000000004");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarObligacionesDelParticipante obligaciones;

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

    private static ObligacionAPagar obligacion(UUID id, String pendiente, int dias) {
        return new ObligacionAPagar(
                id,
                GRUPO,
                PERIODO,
                PARTICIPANTE,
                "APORTE_PERIODICO",
                Dinero.de(pendiente, Moneda.BOB),
                "PENDIENTE",
                LocalDate.of(2026, 12, 10).plusDays(dias),
                false,
                Optional.empty());
    }

    @Test
    @DisplayName(
            "B-39 · 200: la obligacion propia con el saldo pendiente exacto, su moneda, vencimiento, estado y periodo;"
                    + " sin participanteId en la respuesta")
    void unaPropia() throws Exception {
        when(obligaciones.una(eq(OBLIGACION), any())).thenReturn(Optional.of(obligacion(OBLIGACION, "425.00", 0)));

        mvc.perform(get("/aportes/obligaciones/{id}", OBLIGACION).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.obligacionId").value(OBLIGACION.toString()))
                .andExpect(jsonPath("$.pendiente.monto").value("425.00"))
                .andExpect(jsonPath("$.pendiente.moneda").value("BOB"))
                .andExpect(jsonPath("$.vence").value("2026-12-10"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.periodoId").value(PERIODO.toString()))
                .andExpect(jsonPath("$.participanteId").doesNotExist());
    }

    @Test
    @DisplayName("B-39 · 404 sin cuerpo: la obligacion de otro usuario (u otro grupo) o una inexistente")
    void unaAjena() throws Exception {
        when(obligaciones.una(eq(OBLIGACION), any())).thenReturn(Optional.empty());

        mvc.perform(get("/aportes/obligaciones/{id}", OBLIGACION)
                        .with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("B-39 · 401 sin token y 403 sin BILLETERA_VER, sin llegar al caso de uso")
    void sinSesionNiPermiso() throws Exception {
        mvc.perform(get("/aportes/obligaciones/{id}", OBLIGACION)).andExpect(status().isUnauthorized());
        mvc.perform(get("/aportes/obligaciones/{id}", OBLIGACION).with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(obligaciones);
    }

    @Test
    @DisplayName("B-39 · 200: la pagina de abiertas con su cursor; el limite y el cursor llegan al caso de uso")
    void paginaDeAbiertas() throws Exception {
        UUID segunda = UUID.randomUUID();
        when(obligaciones.abiertas(eq(PARTICIPANTE), eq(2), any(), any(), any()))
                .thenReturn(Optional.of(new ConsultarObligacionesDelParticipante.Pagina(
                        List.of(obligacion(OBLIGACION, "300.00", 0), obligacion(segunda, "300.00", 30)),
                        Optional.of(LocalDate.of(2027, 1, 9)),
                        Optional.of(segunda))));

        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .param("limite", "2")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].pendiente.monto").value("300.00"))
                .andExpect(jsonPath("$.proximoDespuesDe").value("2027-01-09"))
                .andExpect(jsonPath("$.proximoDespuesDeId").value(segunda.toString()));
        verify(obligaciones).abiertas(eq(PARTICIPANTE), eq(2), eq(Optional.empty()), eq(Optional.empty()), any());
    }

    @Test
    @DisplayName("B-39 · 404 sin cuerpo: la participacion de otro usuario")
    void abiertasAjenas() throws Exception {
        when(obligaciones.abiertas(eq(PARTICIPANTE), eq(20), any(), any(), any()))
                .thenReturn(Optional.empty());

        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("B-39 · 400: limite fuera de 1..60, o cursor incompleto, sin llegar al caso de uso")
    void limiteOCursorInvalidos() throws Exception {
        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .param("limite", "61")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .param("limite", "0")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .param("despuesDe", "2027-01-09")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(obligaciones);
    }

    @Test
    @DisplayName("CU-134 · con la cuenta suspendida ve sus cuotas; las de otra persona siguen sin existir")
    void cuentaSuspendida() throws Exception {
        var suspendida = Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER");
        when(obligaciones.una(eq(OBLIGACION), any())).thenReturn(Optional.of(obligacion(OBLIGACION, "425.00", 0)));
        when(obligaciones.abiertas(eq(PARTICIPANTE), org.mockito.ArgumentMatchers.anyInt(), any(), any(), any()))
                .thenReturn(Optional.empty());
        mvc.perform(get("/aportes/obligaciones/{id}", OBLIGACION).with(suspendida))
                .andExpect(status().isOk());
        mvc.perform(get("/aportes/obligaciones/{id}", UUID.randomUUID()).with(suspendida))
                .andExpect(status().isNotFound());
        mvc.perform(get("/aportes/participantes/{id}/obligaciones-abiertas", PARTICIPANTE)
                        .with(suspendida))
                .andExpect(status().isNotFound());
    }
}
