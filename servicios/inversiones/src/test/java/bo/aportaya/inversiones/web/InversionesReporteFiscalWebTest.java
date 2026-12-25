package bo.aportaya.inversiones.web;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.inversiones.aplicacion.CU128ReporteFiscal;
import bo.aportaya.inversiones.dominio.OrigenDatos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/**
 * El contrato HTTP del reporte fiscal de {@code /inversiones} (CU-128): las dos fechas, el periodo, el CSV como
 * text/csv y los comprobantes en mas de una moneda. El resto del analisis esta en {@link InversionesAnalisisWebTest}.
 */
@PruebaWeb(InversionesController.class)
@Import({OperacionesDeLaInversion.class, AnalisisDeLaInversion.class})
class InversionesReporteFiscalWebTest extends BaseWebInversiones {

    @Test
    @DisplayName("CU-128 · el reporte exige las dos fechas, rechaza un periodo invalido y el CSV sale como text/csv")
    void reporteFiscal() throws Exception {
        mvc.perform(get("/inversiones/reportes/fiscal")
                        .param("desde", "2026-01-01")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        when(cu128.reporte(eq(LocalDate.of(2026, 12, 31)), eq(LocalDate.of(2026, 1, 1)), any()))
                .thenThrow(new ErrorDeNegocio(CodigoError.de(128, 1), "El periodo es invalido."));
        mvc.perform(get("/inversiones/reportes/fiscal")
                        .param("desde", "2026-12-31")
                        .param("hasta", "2026-01-01")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU128-01"));

        when(cu128.exportarCsv(any(), any(), any())).thenReturn("fecha,comprobante\n");
        mvc.perform(get("/inversiones/reportes/fiscal/exportacion")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-12-31")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string("fecha,comprobante\n"));
        mvc.perform(get("/inversiones/reportes/fiscal")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-12-31")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "CU-128 · con comprobantes en BOB y en USD, totales y montos de conciliacion viajan null y totalesPorMoneda trae un renglon por moneda con su Dinero")
    void reporteFiscalDosMonedas() throws Exception {
        var cero = new BigDecimal("0.00");
        var bob = new CU128ReporteFiscal.Totales(new BigDecimal("20000.00"), cero, cero, cero, cero, cero, cero);
        var usd = new CU128ReporteFiscal.Totales(
                cero,
                new BigDecimal("10000.00"),
                new BigDecimal("197.26"),
                new BigDecimal("19.73"),
                cero,
                cero,
                new BigDecimal("10177.53"));
        when(cu128.reporte(any(), any(), any()))
                .thenReturn(new CU128ReporteFiscal.Reporte(
                        LocalDate.of(2026, 1, 1),
                        LocalDate.of(2026, 12, 31),
                        List.of(),
                        null,
                        List.of(
                                new CU128ReporteFiscal.TotalesPorMoneda(
                                        "BOB", bob, new BigDecimal("20000.00"), new BigDecimal("20000.00"), cero, cero),
                                new CU128ReporteFiscal.TotalesPorMoneda(
                                        "USD",
                                        usd,
                                        cero,
                                        cero,
                                        new BigDecimal("10177.53"),
                                        new BigDecimal("10177.53"))),
                        new CU128ReporteFiscal.Conciliacion(null, null, null, null, 0, 0, 0, true),
                        OrigenDatos.SINTETICO,
                        false,
                        "nota"));

        mvc.perform(get("/inversiones/reportes/fiscal")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-12-31")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasKey("totales")))
                .andExpect(jsonPath("$.totales").value(nullValue()))
                .andExpect(jsonPath("$.conciliacion", hasKey("debitadoEnLibro")))
                .andExpect(jsonPath("$.conciliacion.debitadoEnLibro").value(nullValue()))
                .andExpect(jsonPath("$.conciliacion.cuadra").value(true))
                .andExpect(jsonPath("$.totalesPorMoneda[0].moneda").value("BOB"))
                .andExpect(jsonPath("$.totalesPorMoneda[0].totales.principalSuscrito.monto")
                        .value("20000.00"))
                .andExpect(jsonPath("$.totalesPorMoneda[0].totales.principalSuscrito.moneda")
                        .value("BOB"))
                .andExpect(jsonPath("$.totalesPorMoneda[1].moneda").value("USD"))
                .andExpect(jsonPath("$.totalesPorMoneda[1].totales.netoAcreditado.monto")
                        .value("10177.53"))
                .andExpect(jsonPath("$.totalesPorMoneda[1].totales.netoAcreditado.moneda")
                        .value("USD"))
                .andExpect(jsonPath("$.totalesPorMoneda[1].acreditadoEnLibro.moneda")
                        .value("USD"));
    }

    @Test
    @DisplayName(
            "tipo de respuesta: pedir JSON da el archivo igual, y un rechazo sale en JSON aunque solo se acepte el archivo")
    void tipoDeRespuesta() throws Exception {
        when(cu128.exportarCsv(any(), any(), any()))
                .thenReturn("fecha,comprobante\n")
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(1, 1), "No se puede."));

        mvc.perform(get("/inversiones/reportes/fiscal/exportacion")
                        .header("Accept", "application/json")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-12-31")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
        mvc.perform(get("/inversiones/reportes/fiscal/exportacion")
                        .header("Accept", "text/csv")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-12-31")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.codigo").value("AP-CU01-01"));
    }
}
