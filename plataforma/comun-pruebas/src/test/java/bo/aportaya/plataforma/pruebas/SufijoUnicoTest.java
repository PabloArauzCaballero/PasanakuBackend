package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SufijoUnicoTest {

    @Test
    @DisplayName("concurrencia · cien mil sufijos pedidos a la vez no se repiten, y todos miden 8")
    void noSeRepite() {
        var sufijos = IntStream.range(0, 100_000)
                .parallel()
                .mapToObj(i -> SufijoUnico.nuevo())
                .toList();
        assertThat(sufijos).doesNotHaveDuplicates().allMatch(s -> s.length() == 8);
    }
}
