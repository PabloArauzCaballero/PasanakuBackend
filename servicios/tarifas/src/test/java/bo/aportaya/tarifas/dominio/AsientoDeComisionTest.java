package bo.aportaya.tarifas.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H1.S2.M1 · el asiento propuesto por un devengo de comision: cuadra por construccion, en tres niveles. Importes sinteticos. */
class AsientoDeComisionTest {

    private static Dinero bob(String v) {
        return Dinero.de(v, Moneda.BOB);
    }

    private static BigDecimal suma(List<AsientoDeComision.Partida> ps, boolean debe) {
        return ps.stream().map(p -> (debe ? p.debe() : p.haber()).monto()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    @DisplayName("Correcto · total 11.30 con impuesto 1.30: D por cobrar 11.30 = H ingreso 10.00 + H impuesto 1.30")
    void conImpuesto() {
        var ps = new AsientoDeComision(UUID.randomUUID(), bob("11.30"), bob("1.30")).partidas();
        assertThat(ps)
                .extracting(p -> p.cuenta().name())
                .containsExactly("COMISIONES_POR_COBRAR", "INGRESO_COMISIONES", "IMPUESTO_POR_PAGAR");
        assertThat(suma(ps, true)).isEqualByComparingTo("11.30").isEqualByComparingTo(suma(ps, false));
    }

    @Test
    @DisplayName("Limite · sin impuesto no hay linea de impuesto; exonerado (total cero) no tiene partidas")
    void bordes() {
        var sinImpuesto = new AsientoDeComision(UUID.randomUUID(), bob("10.00"), bob("0.00")).partidas();
        assertThat(sinImpuesto).hasSize(2);
        assertThat(suma(sinImpuesto, true)).isEqualByComparingTo(suma(sinImpuesto, false));

        assertThat(new AsientoDeComision(UUID.randomUUID(), bob("0.00"), bob("0.00")).partidas())
                .isEmpty();
        // el impuesto es TODO el total: no queda linea de ingreso de importe cero (CHECK monto > 0 en el mayor)
        var todoImpuesto = new AsientoDeComision(UUID.randomUUID(), bob("1.30"), bob("1.30")).partidas();
        assertThat(todoImpuesto)
                .extracting(p -> p.cuenta().name())
                .containsExactly("COMISIONES_POR_COBRAR", "IMPUESTO_POR_PAGAR");
    }

    @Test
    @DisplayName("Invalido · importes negativos o un impuesto mayor que el total se rechazan")
    void invalidos() {
        assertThatThrownBy(() -> new AsientoDeComision(UUID.randomUUID(), bob("-1.00"), bob("0.00")))
                .isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> new AsientoDeComision(UUID.randomUUID(), bob("1.00"), bob("2.00")))
                .isInstanceOf(ErrorDeDominio.class);
    }

    @Test
    @DisplayName(
            "Contrato · la carga es origenTipo COMISION, origenId del devengo y partidas con cadenas decimales y moneda")
    void carga() {
        UUID id = UUID.randomUUID();
        var c = new AsientoDeComision(id, bob("11.30"), bob("1.30")).comoCarga();
        assertThat(c).containsEntry("origenTipo", "COMISION").containsEntry("origenId", id.toString());
        assertThat((List<?>) c.get("partidas")).hasSize(3);
    }
}
