package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-034 y ADR-087: la imagen se admite por lo que ES, en tres niveles (correcto, limite, invalido). */
class ImagenDeAnuncioTest {

    @Test
    @DisplayName("correcto: JPG y PNG se reconocen por su contenido, con sus medidas")
    void correcto() throws IOException {
        assertThat(ImagenDeAnuncio.de(imagen("png", 1200, 600))).isEqualTo(new ImagenDeAnuncio("image/png", 1200, 600));
        assertThat(ImagenDeAnuncio.de(imagen("jpg", 1200, 600)).tipoMime()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("limite: 600 y 4096 de lado entran; 599 y 4097 no; dos megas justos si, un byte mas no")
    void limite() throws IOException {
        assertThat(ImagenDeAnuncio.de(imagen("png", 600, 10)).ancho()).isEqualTo(600);
        assertThat(ImagenDeAnuncio.de(imagen("png", 10, 4096)).alto()).isEqualTo(4096);
        rechaza(imagen("png", 599, 599), "muy chica");
        rechaza(imagen("png", 4097, 10), "demasiado grande");

        byte[] justa = Arrays.copyOf(imagen("png", 600, 600), ImagenDeAnuncio.PESO_MAXIMO);
        assertThat(ImagenDeAnuncio.de(justa).tipoMime()).isEqualTo("image/png");
        rechaza(Arrays.copyOf(justa, ImagenDeAnuncio.PESO_MAXIMO + 1), "2 MB");
    }

    @Test
    @DisplayName("invalido: vacio, texto, SVG con script, GIF, PDF y un PNG cortado no entran")
    void invalido() throws IOException {
        rechaza(null, "vacio");
        rechaza(new byte[0], "vacio");
        rechaza("hola".getBytes(StandardCharsets.UTF_8), "JPG o PNG");
        rechaza("<svg onload='x()'></svg>".getBytes(StandardCharsets.UTF_8), "JPG o PNG");
        rechaza("%PDF-1.7 resto".getBytes(StandardCharsets.UTF_8), "JPG o PNG");
        rechaza(imagen("gif", 700, 700), "JPG o PNG");
        rechaza(Arrays.copyOf(imagen("png", 700, 700), 12), "danada");
    }

    @Test
    @DisplayName("solo lo que se subio como archivo es imagen propia")
    void propia() {
        assertThat(ImagenDeAnuncio.esPropia("publicidad/anuncios/abc")).isTrue();
        assertThat(ImagenDeAnuncio.esPropia("https://cdn.ejemplo.bo/pieza.png")).isFalse();
        assertThat(ImagenDeAnuncio.esPropia("socios/expediente/abc")).isFalse();
        assertThat(ImagenDeAnuncio.esPropia(null)).isFalse();
    }

    private static void rechaza(byte[] datos, String porque) {
        assertThatThrownBy(() -> ImagenDeAnuncio.de(datos)).hasMessageContaining(porque);
    }

    private static byte[] imagen(String formato, int ancho, int alto) throws IOException {
        var salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB), formato, salida);
        return salida.toByteArray();
    }
}
