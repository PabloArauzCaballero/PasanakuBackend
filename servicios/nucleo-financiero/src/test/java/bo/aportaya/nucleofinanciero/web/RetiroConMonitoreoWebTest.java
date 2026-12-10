package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion;
import bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * H3.S5.M2 · El retiro automatico con monitoreo, en sus tres niveles contra un DOBLE declarado del puerto
 * {@link MonitoreoDeRetiros} (las reglas reales de Cumplimiento no estan firmadas, regla 97.5.4): correcto (sin alerta
 * sale solo), limite (alerta: queda retenido con su motivo) e invalido (el monitoreo falla: retiene, nunca deja salir).
 */
@PruebaWeb(BilleteraController.class)
@Import(FondeoDeLaBilletera.class)
@MockitoBean(types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class RetiroConMonitoreoWebTest extends BaseDeOperacionesWeb {

    @MockitoBean
    private MonitoreoDeRetiros monitoreo;

    private String retiro(String monto) {
        return """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"instrumentoDestinoId":"%s"}"""
                .formatted(CUENTA, monto, INSTRUMENTO);
    }

    private CU11RetirarSaldo.EntradaRetiro retirar() throws Exception {
        when(cotizaciones.confirmar(any(), any(), any(), anyString(), any(), anyBoolean()))
                .thenReturn(new CotizarOperacion.CostoConfirmado(bob("5.00"), Optional.empty()));
        when(cu11.solicitar(any(), any()))
                .thenReturn(new CU11RetirarSaldo.SalidaRetiro(
                        UUID.randomUUID(), "AUTORIZADA", bob("5.00"), bob("95.00"), UUID.randomUUID()));
        mvc.perform(operar(post("/billetera/retiros"), retiro("100.00"), "BILLETERA_OPERAR"))
                .andExpect(status().isCreated());
        var entrada = ArgumentCaptor.forClass(CU11RetirarSaldo.EntradaRetiro.class);
        verify(cu11).solicitar(entrada.capture(), any());
        return entrada.getValue();
    }

    @Test
    @DisplayName("correcto · sin alerta el retiro sale sin persona: no pide doble aprobacion ni lleva motivo")
    void sinAlerta() throws Exception {
        when(monitoreo.evaluar(any(), any())).thenReturn(Optional.empty());

        var entrada = retirar();

        assertThat(entrada.requiereDobleAprobacion()).isFalse();
        assertThat(entrada.motivoRetencion()).isEmpty();
    }

    @Test
    @DisplayName("limite · con alerta el retiro queda retenido en revision con el motivo de la alerta")
    void conAlerta() throws Exception {
        when(monitoreo.evaluar(any(), any()))
                .thenReturn(Optional.of(new MonitoreoDeRetiros.Alerta(MonitoreoDeRetiros.Alerta.ALERTA_DE_MONITOREO)));

        var entrada = retirar();

        assertThat(entrada.requiereDobleAprobacion()).isTrue();
        assertThat(entrada.motivoRetencion()).contains("ALERTA_DE_MONITOREO");
    }

    @Test
    @DisplayName(
            "invalido · si el monitoreo falla el retiro se RETIENE (MONITOREO_NO_DISPONIBLE): nunca se lee como sin alerta")
    void monitoreoCaido() throws Exception {
        when(monitoreo.evaluar(any(), any())).thenThrow(new IllegalStateException("sin servicio"));

        var entrada = retirar();

        assertThat(entrada.requiereDobleAprobacion()).isTrue();
        assertThat(entrada.motivoRetencion()).contains("MONITOREO_NO_DISPONIBLE");
    }
}
