package bo.aportaya.tarifas.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Metodo;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Resultado;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Vigente;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Las cifras de la pregunta a Contabilidad (#1139), con el IVA al 13 % y el IT al 3 % sobre el neto. */
class CifrasDeLaPreguntaDelIvaTest {

    private static List<Vigente> con(Metodo delIva) {
        return List.of(
                new Vigente(UUID.randomUUID(), "IVA", new BigDecimal("0.13"), delIva),
                new Vigente(UUID.randomUUID(), "IT", new BigDecimal("0.03"), Metodo.SOBRE_PRECIO));
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static void espera(Resultado r, String iva, String it, String neto, String total) {
        assertThat(r.lineas().stream().map(l -> l.monto()).toList()).containsExactly(bob(iva), bob(it));
        assertThat(r.neto()).isEqualTo(bob(neto));
        assertThat(r.total()).isEqualTo(bob(total));
    }

    @Test
    @DisplayName("cuadre: un precio de Bs 10,50 que ya incluye los impuestos")
    void incluidos() {
        espera(
                ImpuestosDelImporte.contenidosEn(bob("10.50"), con(Metodo.INCLUIDO_EN_PRECIO)),
                "1.37",
                "0.27",
                "8.86",
                "10.50");
        espera(
                ImpuestosDelImporte.contenidosEn(bob("10.50"), con(Metodo.SOBRE_PRECIO)),
                "1.18",
                "0.27",
                "9.05",
                "10.50");
    }

    @Test
    @DisplayName("cuadre: un neto de Bs 10,00 al que se suman los impuestos")
    void sumados() {
        espera(
                ImpuestosDelImporte.sumadosA(bob("10.00"), con(Metodo.INCLUIDO_EN_PRECIO)),
                "1.54",
                "0.30",
                "10.00",
                "11.84");
        espera(ImpuestosDelImporte.sumadosA(bob("10.00"), con(Metodo.SOBRE_PRECIO)), "1.30", "0.30", "10.00", "11.60");
    }
}
