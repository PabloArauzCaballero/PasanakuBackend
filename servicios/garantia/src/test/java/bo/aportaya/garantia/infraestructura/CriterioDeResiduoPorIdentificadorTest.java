package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El orden del centavo que sobra: por identificador, el mismo venga como venga la lista. */
class CriterioDeResiduoPorIdentificadorTest {

    @Test
    @DisplayName("correcto y limite: orden estable por identificador; sin participantes no hay orden que dar")
    void ordenEstable() {
        var criterio = new CriterioDeResiduoPorIdentificador();
        UUID a = new UUID(0, 1);
        UUID b = new UUID(0, 2);

        var orden = criterio.de(UUID.randomUUID(), List.of(b, a)).orElseThrow();

        assertThat(orden.keySet()).containsExactly(a, b);
        assertThat(orden.get(a).ordenDeSorteo()).isLessThan(orden.get(b).ordenDeSorteo());
        assertThat(criterio.de(UUID.randomUUID(), List.of()).orElseThrow()).isEmpty();
    }
}
