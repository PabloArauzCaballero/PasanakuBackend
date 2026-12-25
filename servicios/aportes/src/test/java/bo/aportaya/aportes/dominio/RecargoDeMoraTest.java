package bo.aportaya.aportes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El valor de {@code politica_mora} es un porcentaje. La semilla vigente dice {@code 2.00} con tope de Bs 100: estas
 * pruebas usan ESE valor, porque con fracciones el error de cobrar 200 % no se veia.
 */
class RecargoDeMoraTest {

    private static Dinero bob(String monto) {
        return Dinero.de(new BigDecimal(monto), Moneda.BOB);
    }

    private static Dinero recargo(String cuota, int dias, RecargoDeMora.Tipo tipo, String valor) {
        var politica = new RecargoDeMora.Politica(3, tipo, new BigDecimal(valor), bob("100.00"), 15, 30);
        return RecargoDeMora.calcular(bob(cuota), dias, politica).recargo();
    }

    @Test
    @DisplayName("correcto · la politica sembrada (2.00 %) cobra Bs 10,00 sobre una cuota de Bs 500,00, no el tope")
    void dosPorCiento() {
        assertThat(recargo("500.00", 4, RecargoDeMora.Tipo.PORCENTUAL, "2.00")).isEqualTo(bob("10.00"));
        assertThat(recargo("100.00", 4, RecargoDeMora.Tipo.PORCENTUAL, "2.00")).isEqualTo(bob("2.00"));
    }

    @Test
    @DisplayName("limite · dentro de la gracia es cero; el centavo se redondea; el tope sigue mandando")
    void bordes() {
        assertThat(recargo("500.00", 3, RecargoDeMora.Tipo.PORCENTUAL, "2.00")).isEqualTo(bob("0.00"));
        assertThat(recargo("0.25", 4, RecargoDeMora.Tipo.PORCENTUAL, "2.00")).isEqualTo(bob("0.01"));
        assertThat(recargo("50000.00", 4, RecargoDeMora.Tipo.PORCENTUAL, "2.00"))
                .isEqualTo(bob("100.00"));
    }

    @Test
    @DisplayName("invalido · ningun recargo porcentual vigente llega a la mitad de la cuota: 2.00 no es 200 %")
    void nuncaDoscientosPorCiento() {
        assertThat(recargo("100.00", 400, RecargoDeMora.Tipo.PORCENTUAL, "2.00").esMayorQue(bob("50.00")))
                .isFalse();
    }

    @Test
    @DisplayName("invalido · con la cuota y el tope en monedas distintas no se calcula, ni porcentual ni fijo")
    void monedasDistintas() {
        for (var tipo : RecargoDeMora.Tipo.values()) {
            var politica = new RecargoDeMora.Politica(3, tipo, new BigDecimal("2.00"), bob("100.00"), 15, 30);
            assertThatThrownBy(
                            () -> RecargoDeMora.calcular(Dinero.de(new BigDecimal("500.00"), Moneda.USD), 10, politica))
                    .as("%s", tipo)
                    .isInstanceOf(RuntimeException.class);
        }
    }
}
