package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;

/**
 * Tableros · H8.S3.M4 — recargar y retirar. Lo que solo se ve en HTTP: sin clave de idempotencia ni un campo no
 * declarado llegan al caso de uso, el permiso de VER no alcanza para OPERAR, y las reglas que decide la traducción (el
 * umbral de doble aprobación y la evidencia de segundo factor que manda).
 */
@PruebaWeb(
        value = BilleteraController.class,
        properties = {"aportaya.retiro.doble-aprobacion-desde=5000.00"})
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class BilleteraFondeoWebTest extends BaseDeOperacionesWeb {

    /** DOBLE del monitoreo: alerta desde 5000.00, como la regla provisional del entorno (regla 97.5.4). */
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros monitoreo;

    @org.junit.jupiter.api.BeforeEach
    void reglaDeMonitoreo() {
        org.mockito.Mockito.when(monitoreo.evaluar(any(), any())).thenAnswer(i -> {
            var monto = (bo.aportaya.plataforma.dominio.Dinero) i.getArgument(1);
            return monto.monto().compareTo(new java.math.BigDecimal("5000.00")) >= 0
                    ? Optional.of(new bo.aportaya.nucleofinanciero.dominio.puertos.MonitoreoDeRetiros.Alerta(
                            "ALERTA_DE_MONITOREO"))
                    : Optional.empty();
        });
    }

    private static final String RECARGA =
            """
            {"cuentaBilleteraId":"%s","monto":{"monto":"500.00","moneda":"BOB"},"medio":"QR"}"""
                    .formatted(CUENTA);

    @Test
    @DisplayName("F1.L1.M01 · recarga con importe negativo: 400 en el borde, sin llegar al caso de uso")
    void recargaNegativa() throws Exception {
        mvc.perform(operar(post("/billetera/recargas"), RECARGA.replace("500.00", "-500.00"), "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle['monto.monto']").exists());
        verifyNoInteractions(recargas);
        verifyNoInteractions(cu10);
    }

    @Test
    @DisplayName("recarga · 201 con lo que se acreditará y el QR dinámico; la Idempotency-Key llega como clave")
    void recarga() throws Exception {
        when(recargas.solicitarConQr(any(), any()))
                .thenReturn(solicitada(Optional.of(new CobroQr("PASANAKU-PRUEBA|NO-PAGABLE|ref=x", "PRUEBA"))));

        mvc.perform(operar(post("/billetera/recargas"), RECARGA, "BILLETERA_OPERAR"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.acreditara.monto").value("500.00"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.cobroQr.contenido").value("PASANAKU-PRUEBA|NO-PAGABLE|ref=x"))
                .andExpect(jsonPath("$.cobroQr.origen").value("PRUEBA"));

        var entrada = ArgumentCaptor.forClass(SolicitudDeRecarga.class);
        verify(recargas).solicitarConQr(entrada.capture(), any());
        assertThat(entrada.getValue().claveIdempotencia()).isEqualTo(CLAVE);
    }

    @Test
    @DisplayName("recarga · si el proveedor no emite QR, cobroQr no viaja")
    void recargaSinQr() throws Exception {
        when(recargas.solicitarConQr(any(), any())).thenReturn(solicitada(Optional.empty()));

        mvc.perform(operar(post("/billetera/recargas"), RECARGA, "BILLETERA_OPERAR"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cobroQr").doesNotExist());
    }

    private static RecargasConProveedor.Solicitada solicitada(Optional<CobroQr> qr) {
        return new RecargasConProveedor.Solicitada(
                new CU10RecargarSaldo.SalidaSolicitud(
                        UUID.randomUUID(),
                        "PENDIENTE",
                        OffsetDateTime.of(2026, 10, 17, 12, 0, 0, 0, ZoneOffset.UTC),
                        bob("500.00")),
                qr);
    }

    @Test
    @DisplayName("recarga · 400 sin Idempotency-Key o con un campo no declarado; 403 con solo BILLETERA_VER")
    void recargaRechazos() throws Exception {
        mvc.perform(post("/billetera/recargas")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RECARGA))
                .andExpect(status().isBadRequest());
        mvc.perform(operar(
                        post("/billetera/recargas"),
                        RECARGA.replace("\"medio\":\"QR\"", "\"medio\":\"QR\",\"acreditarYa\":true"),
                        "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest());
        mvc.perform(operar(post("/billetera/recargas"), RECARGA, "BILLETERA_VER"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(recargas);
    }

    private static String retiro(String monto, String mfa) {
        return """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"instrumentoDestinoId":"%s"%s}"""
                .formatted(CUENTA, monto, INSTRUMENTO, mfa);
    }

    private ArgumentCaptor<CU11RetirarSaldo.EntradaRetiro> retirar(String cuerpo) throws Exception {
        when(cotizaciones.confirmar(any(), any(), any(), anyString(), any(), anyBoolean()))
                .thenReturn(new CotizarOperacion.CostoConfirmado(bob("5.00"), Optional.empty()));
        when(cu11.solicitar(any(), any()))
                .thenReturn(new CU11RetirarSaldo.SalidaRetiro(
                        UUID.randomUUID(), "AUTORIZADA", bob("5.00"), bob("95.00"), UUID.randomUUID()));
        mvc.perform(operar(post("/billetera/retiros"), cuerpo, "BILLETERA_OPERAR"))
                .andExpect(status().isCreated());
        var entrada = ArgumentCaptor.forClass(CU11RetirarSaldo.EntradaRetiro.class);
        verify(cu11).solicitar(entrada.capture(), any());
        return entrada;
    }

    @Test
    @DisplayName(
            "retiro · sin alerta de monitoreo NO pide doble aprobación ni lleva motivo; la evidenciaMfa manda sobre factorMfa")
    void retiroChico() throws Exception {
        when(segundoFactor.verificado(any(), eq(EVIDENCIA))).thenReturn(true);

        var entrada = retirar(retiro("100.00", ",\"evidenciaMfa\":\"" + EVIDENCIA + "\",\"factorMfa\":\"123456\""));

        assertThat(entrada.getValue().requiereDobleAprobacion()).isFalse();
        assertThat(entrada.getValue().motivoRetencion()).isEmpty();
        assertThat(entrada.getValue().mfaVerificado()).isTrue();
    }

    @Test
    @DisplayName("retiro · límite: EXACTAMENTE el monto de alerta (5000.00) retiene con ALERTA_DE_MONITOREO")
    void retiroEnElUmbral() throws Exception {
        var entrada = retirar(retiro("5000.00", "")).getValue();
        assertThat(entrada.requiereDobleAprobacion()).isTrue();
        assertThat(entrada.motivoRetencion()).contains("ALERTA_DE_MONITOREO");
    }

    @Test
    @DisplayName("retiro · 400 sin el destino que el contrato exige, sin llegar al caso de uso")
    void retiroSinDestino() throws Exception {
        mvc.perform(operar(
                        post("/billetera/retiros"),
                        """
                        {"cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"}}"""
                                .formatted(CUENTA),
                        "BILLETERA_OPERAR"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu11);
    }
}
