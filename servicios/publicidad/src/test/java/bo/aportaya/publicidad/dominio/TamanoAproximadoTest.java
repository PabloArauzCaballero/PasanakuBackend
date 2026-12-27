package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.anuncios.PublicoElegible;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TamanoAproximadoTest {

    @ParameterizedTest
    @CsvSource({"20, 20", "99, 99", "100, 100", "109, 100", "1287, 1200", "999999, 990000"})
    @DisplayName("el tamano se redondea hacia abajo a dos cifras")
    void redondea(int personas, int dice) {
        var p = new PublicoElegible(PublicoDeAnuncio.TODAS, UUID.randomUUID(), "Todas");
        assertThat(p.con(personas, 20).personasAproximadas()).contains(dice);
        assertThat(p.con(19, 20).personasAproximadas()).isEmpty();
    }
}
