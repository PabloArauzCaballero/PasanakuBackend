package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** B-42 · los dos atomos nuevos de CU-80: la particion de la cola y las variables del aviso. Puros. */
class ParticionYVariablesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "SEGURIDAD, OBLIGATORIO",
        "REGULATORIA, OBLIGATORIO",
        "TRANSACCIONAL, TRANSACCIONAL",
        "COBRANZA, TRANSACCIONAL",
        "COMERCIAL, COMERCIAL",
        "SOPORTE, COMERCIAL"
    })
    @DisplayName("D-2: cada categoria del catalogo cae en una particion de CU-83; nada cae en MASIVO")
    void particionPorCategoria(String categoria, String particion) {
        assertThat(ParticionDeEnvio.para(categoria)).isEqualTo(particion);
    }

    @Test
    @DisplayName(
            "D-1/B-58: el importe va con su moneda, el grupo y el periodo son los del evento, el pago es el comprobante")
    void variablesDelAporteAcreditado() {
        UUID pago = UUID.randomUUID();

        var variables =
                VariablesDelAviso.aporteAcreditado(new BigDecimal("500.00"), "BOB", "Pasanaku sintetico", 3, pago);

        assertThat(variables)
                .containsEntry("monto", "500.00 BOB")
                .containsEntry("comprobante", pago.toString())
                .containsEntry("grupo", "Pasanaku sintetico")
                .containsEntry("periodo", "3")
                .hasSize(4);
        // Todas las que pide la plantilla aprobada APORTE_ACREDITADO_* (15-eventos-y-plantillas.sql).
        assertThat(PlantillaRenderizada.render(
                        "Registramos tu aporte de {{monto}} al grupo {{grupo}}, período {{periodo}}. Comprobante"
                                + " {{comprobante}}.",
                        variables))
                .doesNotContain("{{")
                .doesNotContain("(sin dato)");
    }
}
