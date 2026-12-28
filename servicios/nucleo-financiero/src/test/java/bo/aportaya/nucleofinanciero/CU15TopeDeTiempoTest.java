package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/** Estructural: las pruebas del extracto arman la transaccion a mano, y esto mira la que declara el servicio. */
class CU15TopeDeTiempoTest {

    @Test
    @DisplayName("concurrencia: emitir el extracto declara un tope de tiempo en la transaccion de afuera")
    void emitirTieneTope() {
        var emitir = Arrays.stream(CU15EmitirExtracto.class.getMethods())
                .filter(m -> m.getName().equals("emitir"))
                .findFirst()
                .orElseThrow();

        assertThat(emitir.getAnnotation(Transactional.class).timeout()).isEqualTo(20);
    }
}
