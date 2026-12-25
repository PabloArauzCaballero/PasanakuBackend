package bo.aportaya.tarifas.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Metodo;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Vigente;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ImpuestosDelImporteTest {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static Vigente impuesto(String codigo, String alicuota, Metodo metodo) {
        return new Vigente(UUID.randomUUID(), codigo, new BigDecimal(alicuota), metodo);
    }

    @ParameterizedTest(name = "{0} con {1}: impuesto {2}, neto {3}")
    @CsvSource({
        "10.50, INCLUIDO_EN_PRECIO, 1.37, 9.13",
        "10.50, SOBRE_PRECIO, 1.21, 9.29",
        "100.00, INCLUIDO_EN_PRECIO, 13.00, 87.00",
        "113.00, SOBRE_PRECIO, 13.00, 100.00",
        "0.01, INCLUIDO_EN_PRECIO, 0.00, 0.01",
        "0.00, SOBRE_PRECIO, 0.00, 0.00"
    })
    @DisplayName("cuadre: cuanto IVA hay dentro de lo que se paga, por dentro y por fuera")
    void contenidos(String total, Metodo metodo, String iva, String neto) {
        var r = ImpuestosDelImporte.contenidosEn(bob(total), List.of(impuesto("IVA", "0.13", metodo)));

        assertThat(r.impuestos()).isEqualTo(bob(iva));
        assertThat(r.neto()).isEqualTo(bob(neto));
        assertThat(r.total()).isEqualTo(bob(total));
    }

    @ParameterizedTest(name = "neto {0} con {1}: impuesto {2}, total {3}")
    @CsvSource({
        "87.00, INCLUIDO_EN_PRECIO, 13.00, 100.00",
        "100.00, SOBRE_PRECIO, 13.00, 113.00",
        "240.00, INCLUIDO_EN_PRECIO, 35.86, 275.86",
        "240.00, SOBRE_PRECIO, 31.20, 271.20"
    })
    @DisplayName("cuadre: cuanto hay que facturar para quedarse con el neto")
    void sumados(String neto, Metodo metodo, String iva, String total) {
        var r = ImpuestosDelImporte.sumadosA(bob(neto), List.of(impuesto("IVA", "0.13", metodo)));

        assertThat(r.impuestos()).isEqualTo(bob(iva));
        assertThat(r.total()).isEqualTo(bob(total));
    }

    @Test
    @DisplayName("cuadre: con dos impuestos, el neto y las lineas suman el total en cualquier importe")
    void siempreSuman() {
        var dos = List.of(
                impuesto("IVA", "0.13", Metodo.INCLUIDO_EN_PRECIO), impuesto("IT", "0.03", Metodo.SOBRE_PRECIO));
        for (int centavos = 0; centavos <= 5_000; centavos++) {
            Dinero importe = Dinero.de(BigDecimal.valueOf(centavos, 2), Moneda.BOB);
            for (var r : List.of(
                    ImpuestosDelImporte.contenidosEn(importe, dos), ImpuestosDelImporte.sumadosA(importe, dos))) {
                Dinero suma = r.neto();
                for (var linea : r.lineas()) {
                    suma = suma.mas(linea.monto());
                }
                assertThat(suma).as("%s", importe).isEqualTo(r.total());
                assertThat(r.neto().esNegativo()).isFalse();
            }
        }
    }

    @Test
    @DisplayName("rechaza: una alicuota cargada como 13 en vez de 0.13")
    void alicuotaComoPorcentaje() {
        assertThatThrownBy(() -> impuesto("IVA", "13", Metodo.SOBRE_PRECIO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
