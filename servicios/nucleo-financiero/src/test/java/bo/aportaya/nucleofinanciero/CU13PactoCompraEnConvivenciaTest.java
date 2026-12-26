package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * CU-13 / CU-139 · el pacto de la compra con los interruptores apagados (solo perfiles de prueba). Mismas propiedades que {@link
 * CU13ConvivenciaSinConfirmarTest}, para compartir su contexto.
 */
@TestPropertySource(properties = {"COMPRA_EXIGIR_SEGUNDO_FACTOR=false", "TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=false"})
class CU13PactoCompraEnConvivenciaTest extends BaseDePactoDeCompra {

    private static final String OBLIGACION =
            "UPDATE nucleo_financiero.cuenta_billetera SET estado = ? WHERE tipo = 'OBLIGACION_ALIADOS' AND moneda = 'BOB' AND estado = ?";

    @Test
    @DisplayName(
            "compensa · un pago que no se pudo hacer deja la retencion VIGENTE; al cancelar la compra, la plata vuelve")
    void pagoQueNoSePudo() throws Exception {
        cumple("retener-en-convivencia");
        otros.contesta(OtrosServicios.COTIZACIONES, 500, "{}");
        cumple("pagar-11");
        otros.contesta(
                OtrosServicios.COTIZACIONES,
                201,
                """
                {"cotizacionId":"d5100000-0000-4000-8000-0000000000e3","montoComision":{"monto":"60.00","moneda":"BOB"},
                 "montoImpuesto":{"monto":"0.00","moneda":"BOB"},"montoTotal":{"monto":"60.00","moneda":"BOB"},
                 "desglose":[],"validaHasta":"2030-01-01T00:00:00Z","esNueva":true}""");
        cumple("pagar-06");
        otros.tarifaGratuita();
        dslFixtura.execute(OBLIGACION, "CONGELADA", "ACTIVA");
        try {
            cumple("pagar-07");
        } finally {
            dslFixtura.execute(OBLIGACION, "ACTIVA", "CONGELADA");
        }
        assertThat(saldos(billetera)).isEqualTo("940.00/60.00");

        cumple("liberar");
        cumple("pagar-ya-liberada");
        cumple("retener-confirmacion-invalida");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }
}
