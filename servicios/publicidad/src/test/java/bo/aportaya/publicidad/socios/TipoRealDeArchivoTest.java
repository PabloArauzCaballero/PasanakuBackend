package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M2 · el tipo REAL por los primeros bytes (ADR-034), en sus tres niveles: correcto (cada firma reconocida),
 * limite (lo minimo que alcanza, el WebP que es RIFF, el XLSX que es ZIP) e invalido (vacio, ejecutable, binario con
 * NUL). Contenido sintetico armado byte a byte.
 */
class TipoRealDeArchivoTest {

    @Test
    @DisplayName("correcto: PDF, JPEG, PNG, WebP, ZIP y CSV por su firma, no por su nombre")
    void firmas() {
        assertThat(TipoRealDeArchivo.de(BaseDeSocios.pdf())).contains(TipoRealDeArchivo.PDF);
        assertThat(TipoRealDeArchivo.de(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}))
                .contains(TipoRealDeArchivo.JPEG);
        assertThat(TipoRealDeArchivo.de(BaseDeSocios.png())).contains(TipoRealDeArchivo.PNG);
        assertThat(TipoRealDeArchivo.de("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1)))
                .contains(TipoRealDeArchivo.WEBP);
        assertThat(TipoRealDeArchivo.de(new byte[] {'P', 'K', 3, 4, 0, 0})).contains(TipoRealDeArchivo.ZIP);
        assertThat(TipoRealDeArchivo.de("nombre;precio\nTaza;12.50\n".getBytes(StandardCharsets.UTF_8)))
                .contains(TipoRealDeArchivo.CSV);
    }

    @Test
    @DisplayName("límite: 4 bytes alcanzan; un RIFF que no es WebP no es imagen; un PDF sin guion no es PDF")
    void bordes() {
        assertThat(TipoRealDeArchivo.de(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}))
                .contains(TipoRealDeArchivo.JPEG);
        assertThat(TipoRealDeArchivo.de("RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1)))
                .isNotEqualTo(java.util.Optional.of(TipoRealDeArchivo.WEBP));
        assertThat(TipoRealDeArchivo.de("%PDF".getBytes(StandardCharsets.US_ASCII)))
                .isNotEqualTo(java.util.Optional.of(TipoRealDeArchivo.PDF));
    }

    @Test
    @DisplayName("inválido: nulo, menos de 4 bytes, un ejecutable o un binario con NUL no tienen tipo")
    void invalidos() {
        assertThat(TipoRealDeArchivo.de(null)).isEmpty();
        assertThat(TipoRealDeArchivo.de(new byte[] {1, 2})).isEmpty();
        assertThat(TipoRealDeArchivo.de(BaseDeSocios.ejecutable())).isEmpty();
        assertThat(TipoRealDeArchivo.de(new byte[] {'a', 'b', 0, 'c', 'd'})).isEmpty();
    }
}
