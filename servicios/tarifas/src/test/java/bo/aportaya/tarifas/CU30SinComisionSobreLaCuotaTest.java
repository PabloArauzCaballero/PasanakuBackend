package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Decision del dueno (2026-12-30): se retira la comision del cobro por QR de la cuota. */
class CU30SinComisionSobreLaCuotaTest extends BaseDeComisionDeOrdenCobrada {

    @Test
    @DisplayName(
            "Dado un tarifario con un concepto porcentual sobre la cuota · Cuando se cotiza la cuota · Entonces aun con "
                    + "un concepto porcentual publicado sobre la cuota, la cotizacion sale en cero y sin impuesto")
    void laCuotaNoPagaComision() {
        String codigo = "TAR-" + corto();
        UUID tarifario = fixtura.tarifarioVigente(codigo);
        fixtura.conceptoPorcentual(
                tarifario,
                hechoDeLaCuota(),
                fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO"),
                facturacion.cuentaDeIngreso(),
                "COM-CUOTA",
                "0.0250",
                null,
                null,
                true,
                false,
                "PLATAFORMA_ASUME");
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID grupo = escenario.grupo();
        misGrupos.add(grupo);
        Caso cuota = new Caso(codigo, "APORTE_ACREDITADO", usuario, grupo, contextoDe(usuario));

        for (String importe : new String[] {"0.01", "500.00", "1000000.00"}) {
            var cotizacion = cotizarComoAportes(cuota, importe, "sin-comision-" + importe);

            assertThat(cotizacion.montoComision().monto()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(cotizacion.montoImpuesto().monto()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(cotizacion.montoTotal().monto()).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    private UUID hechoDeLaCuota() {
        if (contar("SELECT count(*)::int FROM tarifas.catalogo_hecho_generador WHERE codigo = 'APORTE_ACREDITADO'")
                == 0) {
            return fixtura.hechoGenerador("APORTE_ACREDITADO");
        }
        return fixtura.hechoExistente("APORTE_ACREDITADO");
    }
}
