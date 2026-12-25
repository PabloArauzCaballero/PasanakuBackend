package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SaldoAlCerrarTest {

    private static boolean explica(String sellado, String antes, String... enCurso) {
        return SaldoAlCerrar.explica(
                new BigDecimal(sellado),
                new BigDecimal(antes),
                Stream.of(enCurso).map(BigDecimal::new).toList());
    }

    @Test
    @DisplayName("cuadre: sin nada en curso, solo vale el saldo exacto, con cualquier cantidad de decimales")
    void quieto() {
        assertThat(explica("100.00", "100")).isTrue();
        assertThat(explica("0", "0.00")).isTrue();
        assertThat(explica("100.01", "100")).isFalse();
    }

    @Test
    @DisplayName("cuadre: vale el segundo pago sin el primero, si confirmo antes y el cierre corrio en el medio")
    void desordenado() {
        assertThat(explica("120.00", "100", "10", "20")).isTrue();
        assertThat(explica("100.00", "100", "10", "20")).isTrue();
        assertThat(explica("130.00", "100", "10", "20")).isTrue();
        assertThat(explica("75.00", "100", "-25", "50")).isTrue();
    }

    @Test
    @DisplayName("rechaza un saldo que ninguna combinacion de lo que estaba en curso explica")
    void ninguna() {
        assertThat(explica("115.00", "100", "10", "20")).isFalse();
        assertThat(explica("90.00", "100", "10", "20")).isFalse();
    }

    @Test
    @DisplayName("limite: con cientos de operaciones en curso termina, y el saldo en orden sigue valiendo")
    void muchas() {
        List<BigDecimal> distintas = Stream.iterate(BigDecimal.ONE, m -> m.multiply(BigDecimal.TWO))
                .limit(200)
                .toList();
        assertThat(SaldoAlCerrar.explica(new BigDecimal("1023"), BigDecimal.ZERO, distintas))
                .isTrue();
        assertThat(SaldoAlCerrar.explica(new BigDecimal("-1"), BigDecimal.ZERO, distintas))
                .isFalse();
        assertThat(SaldoAlCerrar.explica(
                        new BigDecimal("500"), BigDecimal.ZERO, Collections.nCopies(500, BigDecimal.ONE)))
                .isTrue();
    }
}
