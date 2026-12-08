package bo.aportaya.garantia.dominio;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.ResiduoDeRedondeo.Parte;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F3.S3.M8: el residuo se asigna, nunca se pierde; orden: nivel desc, luego sorteo. */
class ResiduoDeRedondeoTest {

    private static Parte parte(int nivel, int sorteo) {
        return new Parte(UUID.randomUUID(), BigDecimal.ONE, nivel, sorteo);
    }

    private static Dinero suma(List<ResiduoDeRedondeo.Asignacion> a) {
        return a.stream().map(ResiduoDeRedondeo.Asignacion::monto).reduce(Dinero.cero(BOB), Dinero::mas);
    }

    @Test
    @DisplayName("Correcto: division exacta no deja residuo")
    void exacta() {
        var partes = List.of(parte(1, 1), parte(1, 2));
        var r = ResiduoDeRedondeo.repartir(Dinero.de("10.00", BOB), partes);
        assertThat(r)
                .extracting(a -> a.monto().toString())
                .containsOnly(Dinero.de("5.00", BOB).toString());
    }

    @Test
    @DisplayName("Limite: 100.00 entre 3 -> el centavo sobrante va al de mayor nivel")
    void centavoAlMayorNivel() {
        var bajo = parte(1, 1);
        var alto = parte(3, 3);
        var medio = parte(2, 2);
        var r = ResiduoDeRedondeo.repartir(Dinero.de("100.00", BOB), List.of(bajo, alto, medio));
        assertThat(suma(r)).isEqualTo(Dinero.de("100.00", BOB));
        assertThat(r.get(1).monto()).isEqualTo(Dinero.de("33.34", BOB));
        assertThat(r.get(0).monto()).isEqualTo(Dinero.de("33.33", BOB));
        assertThat(r.get(2).monto()).isEqualTo(Dinero.de("33.33", BOB));
    }

    @Test
    @DisplayName("Limite: a igual nivel desempata el sorteo; dos centavos de residuo")
    void desempateSorteo() {
        var a = parte(2, 5);
        var b = parte(2, 1);
        var c = parte(2, 9);
        var d = parte(2, 3);
        var r = ResiduoDeRedondeo.repartir(Dinero.de("0.02", BOB), List.of(a, b, c, d));
        assertThat(suma(r)).isEqualTo(Dinero.de("0.02", BOB));
        // sorteo 1 (b) y 3 (d) reciben un centavo
        assertThat(r.get(1).monto()).isEqualTo(Dinero.de("0.01", BOB));
        assertThat(r.get(3).monto()).isEqualTo(Dinero.de("0.01", BOB));
        assertThat(r.get(0).monto()).isEqualTo(Dinero.de("0.00", BOB));
    }

    @Test
    @DisplayName("Limite: total cero y pesos desiguales siempre cuadran")
    void cuadraSiempre() {
        var partes = List.of(
                new Parte(UUID.randomUUID(), new BigDecimal("7"), 1, 1),
                new Parte(UUID.randomUUID(), new BigDecimal("11"), 2, 2),
                new Parte(UUID.randomUUID(), new BigDecimal("13"), 3, 3));
        for (String t : List.of("0.00", "0.01", "1.00", "99.99", "1234.57")) {
            assertThat(suma(ResiduoDeRedondeo.repartir(Dinero.de(t, BOB), partes)))
                    .isEqualTo(Dinero.de(t, BOB));
        }
    }

    @Test
    @DisplayName("Invalido: sin participantes, total negativo o pesos en cero se rechazan")
    void invalidos() {
        assertThatThrownBy(() -> ResiduoDeRedondeo.repartir(Dinero.de("1.00", BOB), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ResiduoDeRedondeo.repartir(Dinero.de("-1.00", BOB), List.of(parte(1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ResiduoDeRedondeo.repartir(
                        Dinero.de("1.00", BOB), List.of(new Parte(UUID.randomUUID(), BigDecimal.ZERO, 1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
