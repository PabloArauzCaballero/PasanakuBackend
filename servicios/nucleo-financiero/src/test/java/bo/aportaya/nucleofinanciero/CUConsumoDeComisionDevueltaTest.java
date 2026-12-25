package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta.Resultado;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Regla 91.6.4 · contra-asiento de la comision devuelta: casos correctos y limite (ver {@link BaseDeComisionDevuelta}). */
class CUConsumoDeComisionDevueltaTest extends BaseDeComisionDevuelta {

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName(
            "correcto + duplicado: devolver TODO (11.30, impuesto 1.30) dos veces deja UNA reversa enlazada y el devengo en cero")
    void devolucionTotalUnaVez() {
        UUID devengo = devengoAsentado("11.30", "1.30");
        var e = devuelta(devengo, "11.30", true);

        var primera = devolver(e);
        var segunda = devolver(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(segunda.asientoId()).isEmpty();
        assertThat(asientos(devengo)).isEqualTo(2); // el devengo + UNA reversa
        assertThat(marcas(e.eventoId())).isEqualTo(1);
        UUID reversa = primera.asientoId().orElseThrow();
        assertThat(dsl.fetchValue(
                        """
                        SELECT o.origen_id FROM nucleo_financiero.asiento_contable r
                          JOIN nucleo_financiero.asiento_contable o ON o.id = r.asiento_reversa_id
                         WHERE r.id = ?
                        """,
                        reversa))
                .isEqualTo(devengo);
        assertThat(suma(reversa, "debe")).isEqualByComparingTo("11.30").isEqualByComparingTo(suma(reversa, "haber"));
        for (String c : List.of(cxc, ingreso, impuesto)) {
            assertThat(saldo(devengo, c)).isEqualByComparingTo("0.00");
        }
        evidencia("reversa-total", reversa);
        System.out.printf(
                "EVIDENCIA idempotencia · 1ra=%s 2da=%s asientos_del_devengo=%d marcas=%d%n",
                primera.resultado(), segunda.resultado(), asientos(devengo), marcas(e.eventoId()));
    }

    @Test
    @DisplayName(
            "correcto: devolver 5.00 de 11.30 asienta D ingreso 4.42 + D impuesto 0.58 / H por cobrar 5.00 (proporcional)")
    void devolucionParcial() {
        UUID devengo = devengoAsentado("11.30", "1.30");

        var r = devolver(devuelta(devengo, "5.00", false));

        assertThat(r.resultado()).isEqualTo(Resultado.REGISTRADO);
        UUID a = r.asientoId().orElseThrow();
        assertThat(suma(a, "debe")).isEqualByComparingTo("5.00").isEqualByComparingTo(suma(a, "haber"));
        assertThat(saldo(devengo, cxc)).isEqualByComparingTo("6.30");
        assertThat(saldo(devengo, ingreso)).isEqualByComparingTo("-5.58"); // 10.00 - 4.42, acreedora
        assertThat(saldo(devengo, impuesto)).isEqualByComparingTo("-0.72"); // 1.30 - 0.58
        assertThat(dsl.fetchValue("SELECT asiento_reversa_id FROM nucleo_financiero.asiento_contable WHERE id = ?", a))
                .isNull();
        evidencia("parcial-5.00", a);
    }

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName(
            "limite: tres devoluciones (3.33 + 3.33 + 4.64) dejan el devengo en CERO en cada cuenta: la ultima toma el remanente")
    void variasParcialesCuadranACero() {
        UUID devengo = devengoAsentado("11.30", "1.30");

        devolver(devuelta(devengo, "3.33", false));
        devolver(devuelta(devengo, "3.33", false));
        var ultima = devolver(devuelta(devengo, "4.64", true));

        assertThat(ultima.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(asientos(devengo)).isEqualTo(4);
        for (String c : List.of(cxc, ingreso, impuesto)) {
            assertThat(saldo(devengo, c)).as(c).isEqualByComparingTo("0.00");
        }
        evidencia("ultima-de-tres-4.64", ultima.asientoId().orElseThrow());
        System.out.printf(
                "EVIDENCIA cuadre · tras 3 devoluciones: saldo CxC=%s ingreso=%s impuesto=%s%n",
                saldo(devengo, cxc), saldo(devengo, ingreso), saldo(devengo, impuesto));
    }

    @Test
    @DisplayName(
            "limite: fuera de orden — llega primero la 'total' (6.30) y despues la previa (5.00): igual queda en cero")
    void fueraDeOrden() {
        UUID devengo = devengoAsentado("11.30", "1.30");

        var total = devolver(devuelta(devengo, "6.30", true));
        var previa = devolver(devuelta(devengo, "5.00", false));

        assertThat(total.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(previa.resultado()).isEqualTo(Resultado.REGISTRADO);
        for (String c : List.of(cxc, ingreso, impuesto)) {
            assertThat(saldo(devengo, c)).as(c).isEqualByComparingTo("0.00");
        }
    }

    @Test
    @DisplayName(
            "limite: residuo de redondeo — devengo 0.60 (impuesto 0.10), devolver 0.03: HALF_EVEN da 0.00 + 0.02, el centavo va al ingreso")
    void residuoDeRedondeo() {
        UUID devengo = devengoAsentado("0.60", "0.10");

        var r = devolver(devuelta(devengo, "0.03", false));

        UUID a = r.asientoId().orElseThrow();
        assertThat(suma(a, "debe")).isEqualByComparingTo("0.03").isEqualByComparingTo(suma(a, "haber"));
        assertThat(lineas(a)).extracting(l -> l.get(0)).containsExactlyInAnyOrder(cxc, ingreso); // sin linea de 0.00
        assertThat(saldo(devengo, ingreso)).isEqualByComparingTo("-0.47");
        assertThat(saldo(devengo, impuesto)).isEqualByComparingTo("-0.10");
        evidencia("residuo-0.03", a);
    }

    @Test
    @DisplayName("limite: devengo sin impuesto (dos lineas) y devolucion de un centavo")
    void sinImpuestoUnCentavo() {
        UUID devengo = devengoAsentado("10.00", "0.00");

        var r = devolver(devuelta(devengo, "0.01", false));

        UUID a = r.asientoId().orElseThrow();
        assertThat(lineas(a)).hasSize(2);
        assertThat(saldo(devengo, cxc)).isEqualByComparingTo("9.99");
    }
}
