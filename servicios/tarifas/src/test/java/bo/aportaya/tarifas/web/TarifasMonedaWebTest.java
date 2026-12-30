package bo.aportaya.tarifas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.aplicacion.MonedaQueNoCoincide;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Contrato 1.1.0 de tarifas (EJEC-7b, B-10, regla 91.1.2): la {@code moneda} al lado de los importes de la
 * publicacion (CU-34) y del cierre mensual (CU-35). La matriz de permisos de estas rutas vive en
 * {@code TarifasControllerWebTest} y {@code SeguridadWebTest}; aca, la forma del JSON y los rechazos de moneda.
 */
@PruebaWeb(TarifasController.class)
@org.springframework.context.annotation.Import(PropuestasWeb.class)
class TarifasMonedaWebTest {

    private static final UUID TARIFARIO = UUID.fromString("b8000000-0000-4000-8000-000000000001");
    private static final UUID CAMBIO = UUID.fromString("b8000000-0000-4000-8000-000000000002");
    private static final UUID LIQUIDACION = UUID.fromString("b8000000-0000-4000-8000-000000000003");

    private static final String PUBLICACION =
            """
            {"tarifarioBaseId":"b8000000-0000-4000-8000-000000000001","nombre":"Tarifario 2026-Q3",
             "tipoCambio":"INCREMENTO","diasPreaviso":30,
             "actaComite":"ACTA-2026-015","urlPublicacion":"https://aportaya.bo/tarifas/2026q3",
             "hashDocumento":"%s","canalAviso":"CORREO","deltaIngresoEstimado":"1200.00"%s}
            """;

    @Autowired
    private MockMvc mvc;

    // Comparten controlador; no se llaman aca.
    @MockitoBean
    private ParametrosWeb parametrosWeb;

    @MockitoBean
    private CotizacionesDelDolarWeb cotizacionesDelDolarWeb;

    @MockitoBean
    private bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor consultarCostos;

    @MockitoBean
    private ConsultarTarifarioVigente vigentes;

    @MockitoBean
    private bo.aportaya.tarifas.aplicacion.ConsultarTarifarios historial;

    @MockitoBean
    private CU34PublicarTarifario cu34;

    @MockitoBean
    private bo.aportaya.tarifas.aplicacion.CU34ProponerTarifario cu34Propuesta;

    @MockitoBean
    private CU35CerrarLiquidacion cu35;

    @MockitoBean
    private CU36ResolverPrecio cu36;

    private static bo.aportaya.tarifas.dominio.Propuesta propuesta() {
        return new bo.aportaya.tarifas.dominio.Propuesta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "TAR",
                "Tarifario sintetico",
                "INCREMENTO",
                30,
                "ACTA-SINT",
                "https://ejemplo.invalid/t",
                "ab".repeat(32),
                "CORREO",
                true,
                BigDecimal.ZERO,
                "BOB",
                0,
                "PROPUESTA",
                UUID.randomUUID(),
                OffsetDateTime.now(ZoneOffset.UTC),
                null,
                null,
                null,
                null);
    }

    private ResultActions publicar(String monedaJson) throws Exception {
        return mvc.perform(post("/tarifas/tarifarios/propuestas")
                .with(Sesiones.como("ADMIN_PLATAFORMA", "TARIFARIO_PROPONER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(PUBLICACION.formatted("ab".repeat(32), monedaJson)));
    }

    private ResultActions cerrar(String cuerpo) throws Exception {
        return mvc.perform(post("/tarifas/liquidaciones/{periodo}/cierre", "2026-10")
                .with(Sesiones.como("CONTADOR", "LIQUIDACION_COMISIONES_CERRAR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private static CU35CerrarLiquidacion.SalidaLiquidacion liquidacion(String moneda, boolean yaExistia) {
        return new CU35CerrarLiquidacion.SalidaLiquidacion(
                LIQUIDACION,
                "2026-10",
                new BigDecimal("54.00"),
                new BigDecimal("50.50"),
                moneda,
                true,
                yaExistia,
                null);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BOB", "USD"})
    @DisplayName("CU-34 · la moneda opcional del delta llega al caso de uso tal cual")
    void laMonedaDelDeltaLlega(String moneda) throws Exception {
        when(cu34Propuesta.proponer(any(), any(), any())).thenReturn(propuesta());

        publicar(",\"moneda\":\"" + moneda + "\"").andExpect(status().isCreated());

        var capturada = ArgumentCaptor.forClass(CU34PublicarTarifario.EntradaPublicacion.class);
        verify(cu34Propuesta).proponer(capturada.capture(), any(), any());
        assertThat(capturada.getValue().moneda()).isEqualTo(moneda);
    }

    @Test
    @DisplayName("CU-34 · sin moneda el delta queda en la del tarifario base: al caso de uso llega null")
    void sinMonedaLlegaNull() throws Exception {
        when(cu34Propuesta.proponer(any(), any(), any())).thenReturn(propuesta());

        publicar("").andExpect(status().isCreated());

        var capturada = ArgumentCaptor.forClass(CU34PublicarTarifario.EntradaPublicacion.class);
        verify(cu34Propuesta).proponer(capturada.capture(), any(), any());
        assertThat(capturada.getValue().moneda()).isNull();
    }

    @Test
    @DisplayName("CU-34 · 400 AP-VAL-01 en el campo moneda cuando contradice la del tarifario base")
    void monedaQueContradiceLaBase() throws Exception {
        when(cu34Propuesta.proponer(any(), any(), any()))
                .thenThrow(new MonedaQueNoCoincide(
                        "moneda", "La moneda del delta (BOB) no es la del tarifario base (USD)."));

        publicar(",\"moneda\":\"BOB\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle.moneda")
                        .value("La moneda del delta (BOB) no es la del tarifario base (USD)."));
    }

    @Test
    @DisplayName("CU-34 · 400: una moneda que el contrato no enumera no llega al caso de uso")
    void monedaFueraDelContrato() throws Exception {
        publicar(",\"moneda\":\"EUR\"").andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(cu34Propuesta);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BOB", "USD"})
    @DisplayName("CU-35 · la liquidacion cerrada trae la moneda de sus importes")
    void liquidacionConMoneda(String moneda) throws Exception {
        when(cu35.cerrar(any(), any())).thenReturn(liquidacion(moneda, false));

        cerrar("{\"diasSinCerrar\":0,\"excepcionesAbiertas\":0,\"saldoDeLaCuentaDeIngresos\":\"54.00\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalCobrado").value("54.00"))
                .andExpect(jsonPath("$.ingresoNeto").value("50.50"))
                .andExpect(jsonPath("$.moneda").value(moneda));
    }

    @Test
    @DisplayName("CU-35 · un mes sin movimientos trae moneda null, presente y no inventada")
    void liquidacionSinMoneda() throws Exception {
        when(cu35.cerrar(any(), any())).thenReturn(liquidacion(null, true));

        cerrar("{\"diasSinCerrar\":0,\"excepcionesAbiertas\":0,\"saldoDeLaCuentaDeIngresos\":\"0.00\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moneda").hasJsonPath())
                .andExpect(jsonPath("$.moneda").isEmpty());
    }

    @Test
    @DisplayName("CU-35 · la moneda opcional del saldo del mayor llega al caso de uso")
    void laMonedaDelSaldoLlega() throws Exception {
        when(cu35.cerrar(any(), any())).thenReturn(liquidacion("USD", false));

        cerrar(
                        "{\"diasSinCerrar\":0,\"excepcionesAbiertas\":0,\"saldoDeLaCuentaDeIngresos\":\"54.00\",\"moneda\":\"USD\"}")
                .andExpect(status().isCreated());

        var capturada = ArgumentCaptor.forClass(CU35CerrarLiquidacion.EntradaLiquidacion.class);
        verify(cu35).cerrar(capturada.capture(), any());
        assertThat(capturada.getValue().moneda()).isEqualTo("USD");
    }

    @Test
    @DisplayName("CU-35 · 400 AP-VAL-01 en el campo moneda cuando el saldo viene en otra moneda que el consolidado")
    void saldoEnOtraMoneda() throws Exception {
        when(cu35.cerrar(any(), any()))
                .thenThrow(new MonedaQueNoCoincide(
                        "moneda", "La moneda del saldo (BOB) no es la del consolidado del mes (USD)."));

        cerrar(
                        "{\"diasSinCerrar\":0,\"excepcionesAbiertas\":0,\"saldoDeLaCuentaDeIngresos\":\"54.00\",\"moneda\":\"BOB\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle.moneda").exists());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"XYZ", "bob", "EUR"})
    @DisplayName("CU-35 · 400: una moneda del saldo que el contrato no enumera no llega al caso de uso")
    void monedaDelSaldoFueraDelContrato(String moneda) throws Exception {
        cerrar("{\"diasSinCerrar\":0,\"excepcionesAbiertas\":0,\"saldoDeLaCuentaDeIngresos\":\"54.00\",\"moneda\":\""
                        + moneda + "\"}")
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(cu35);
    }

    @Test
    @DisplayName(
            "CU-35 · 422 AP-CU35-06 cuando el pedido llega sin moneda y el mes trae mas de una (P-27: una liquidacion por moneda)")
    @ExtendWith(OutputCaptureExtension.class)
    void mesConDosMonedas(CapturedOutput salida) throws Exception {
        // R7-22: el rechazo le dice al operador QUE monedas encontro (detalle del contrato, sin datos de personas) y
        // su codigo queda en la bitacora con la traza y sin el texto, por el manejador global; no hay evento ni tabla.
        when(cu35.cerrar(any(), any()))
                .thenThrow(new ErrorDeNegocio(
                        CodigoError.de(35, 6),
                        "El mes 2026-10 trae importes en mas de una moneda (BOB, USD).",
                        Map.of("periodo", "2026-10", "monedas", List.of("BOB", "USD"))));

        cerrar("{\"diasSinCerrar\":0,\"excepcionesAbiertas\":0,\"saldoDeLaCuentaDeIngresos\":\"54.00\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU35-06"))
                .andExpect(jsonPath("$.detalle.periodo").value("2026-10"))
                .andExpect(jsonPath("$.detalle.monedas[0]").value("BOB"))
                .andExpect(jsonPath("$.detalle.monedas[1]").value("USD"))
                .andExpect(jsonPath("$.trazaId").isNotEmpty());

        assertThat(salida.getAll())
                .containsPattern("traza=[0-9a-f-]{36} cu=CU-35 [^\\]]*\\] - regla de negocio AP-CU35-06")
                .doesNotContain("importes en mas de una moneda");
    }
}
