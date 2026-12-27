package bo.aportaya.garantia.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El codigo cabe en su columna (20) y no se repite, por mas veces que la cuota se reprograme. */
class CodigoDelExpedienteAutomaticoTest {

    @Test
    @DisplayName("el codigo no pasa de 20 caracteres ni se repite, tampoco desde el decimo reemplazo")
    void cabeSiempre() {
        UUID cuota = UUID.fromString("0123abcd-4567-4000-8000-0123456789ab");
        var codigos = IntStream.rangeClosed(0, 120)
                .mapToObj(n -> AperturaAutomaticaDelExpediente.codigoDe(cuota, n))
                .toList();

        assertThat(codigos).doesNotHaveDuplicates().allMatch(c -> c.length() <= 20);
        assertThat(codigos).startsWith("MORA-0123ABCD4567400", "MORA-0123ABCD4567-R1");
    }
}
