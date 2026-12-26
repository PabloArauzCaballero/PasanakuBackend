package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-087: ni un porcentaje inventado, ni un publico que no se comprueba. */
class DesempenoYPublicoTest {

    @Test
    @DisplayName("cero vistas es «sin medicion», no cero por ciento")
    void sinMedicion() {
        var nada = new Desempeno(0, 0, true, 0, BigDecimal.ZERO);
        assertThat(nada.sinMedicion()).isTrue();
        assertThat(nada.porcentajeDeToques()).isEmpty();
    }

    @Test
    @DisplayName("con vistas, el porcentaje va con dos decimales; sin pagina a donde llevar, no hay porcentaje")
    void porcentaje() {
        assertThat(new Desempeno(3, 2, true, 1, BigDecimal.ZERO).porcentajeDeToques())
                .contains(new BigDecimal("33.33"));
        assertThat(new Desempeno(3, 2, true, 0, BigDecimal.ZERO).porcentajeDeToques())
                .contains(new BigDecimal("0.00"));
        assertThat(new Desempeno(3, 2, false, 0, BigDecimal.ZERO).porcentajeDeToques())
                .isEmpty();
    }

    @Test
    @DisplayName("cada publico incluye solo a quien dice; sin saber el telefono no entra en uno por telefono")
    void publicos() {
        assertThat(PublicoDeAnuncio.TODAS.incluye(null, () -> false)).isTrue();
        assertThat(PublicoDeAnuncio.ANDROID.incluye("ANDROID", () -> false)).isTrue();
        assertThat(PublicoDeAnuncio.ANDROID.incluye("IPHONE", () -> false)).isFalse();
        assertThat(PublicoDeAnuncio.IPHONE.incluye(null, () -> false)).isFalse();
        assertThat(PublicoDeAnuncio.COMPRO_EN_LA_TIENDA.incluye(null, () -> true))
                .isTrue();
        assertThat(PublicoDeAnuncio.SIN_COMPRAS.incluye(null, () -> true)).isFalse();
        assertThat(PublicoDeAnuncio.de("CIUDAD")).isEmpty();
        assertThat(PublicoDeAnuncio.de(null)).isEmpty();
    }

    @Test
    @DisplayName("cobrando por toque, sin plata para un toque mas hoy no se muestra")
    void elToqueTambienTieneTope() {
        assertThat(porToque("3.00", "2.99").puedeEntregar()).isFalse();
        assertThat(porToque("3.00", "3.00").puedeEntregar()).isTrue();
    }

    private static SubastaDelEspacio.Candidato porToque(String puja, String diario) {
        return new SubastaDelEspacio.Candidato(
                UUID.randomUUID(),
                UUID.randomUUID(),
                SubastaDelEspacio.CPC,
                new BigDecimal(puja),
                new BigDecimal(diario),
                BigDecimal.ZERO,
                new BigDecimal("1000"),
                Optional.empty());
    }
}
