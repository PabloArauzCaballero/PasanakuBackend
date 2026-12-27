package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El tope de medidas, leido de la cabecera. */
class MedidasDeFotoTest {

    @Test
    @DisplayName("correcto: una foto comun entra, en JPEG, PNG y WebP")
    void comun() throws IOException {
        assertThat(MedidasDeFoto.admite(foto("jpg", 400, 300), "image/jpeg")).isTrue();
        assertThat(MedidasDeFoto.admite(foto("png", 400, 300), "image/png")).isTrue();
        assertThat(MedidasDeFoto.admite(lienzo(4000, 3000), "image/webp")).isTrue();
    }

    @Test
    @DisplayName("límite: 8000 de lado y 25 millones de pixeles entran; uno mas, no")
    void bordes() throws IOException {
        assertThat(MedidasDeFoto.caben(8000, 3125)).isTrue();
        assertThat(MedidasDeFoto.caben(8000, 3126)).isFalse();
        assertThat(MedidasDeFoto.admite(foto("png", 8000, 2), "image/png")).isTrue();
        assertThat(MedidasDeFoto.admite(foto("png", 8001, 2), "image/png")).isFalse();
        assertThat(MedidasDeFoto.admite(foto("jpg", 2, 8001), "image/jpeg")).isFalse();
        assertThat(MedidasDeFoto.admite(lienzo(8001, 1), "image/webp")).isFalse();
    }

    @Test
    @DisplayName("inválido: una cabecera ilegible no se juzga aca")
    void ilegible() {
        assertThat(MedidasDeFoto.admite(new byte[] {1, 2, 3}, "image/png")).isTrue();
        assertThat(MedidasDeFoto.admite(new byte[] {1, 2, 3}, "image/webp")).isTrue();
    }

    @Test
    @DisplayName("límite: en WebP se mira cada imagen, con y sin perdida, y lo que no dice medidas se deja pasar")
    void trozosDeWebp() {
        assertThat(MedidasDeFoto.admite(webp("VP8 ", conPerdida(8000, 10)), "image/webp"))
                .isTrue();
        assertThat(MedidasDeFoto.admite(webp("VP8 ", conPerdida(8001, 10)), "image/webp"))
                .isFalse();
        assertThat(MedidasDeFoto.admite(webp("VP8L", sinPerdida(8000, 10)), "image/webp"))
                .isTrue();
        assertThat(MedidasDeFoto.admite(webp("VP8L", sinPerdida(5001, 5000)), "image/webp"))
                .isFalse();
        assertThat(MedidasDeFoto.admite(webp("ICCP", new byte[3]), "image/webp"))
                .isTrue();
        byte[] cortado = webp("ICCP", new byte[4]);
        cortado[16] = 100; // dice mas de lo que queda
        assertThat(MedidasDeFoto.admite(cortado, "image/webp")).isTrue();
        cortado[19] = -1; // largo negativo
        assertThat(MedidasDeFoto.admite(cortado, "image/webp")).isTrue();
        assertThat(MedidasDeFoto.admite(new byte[1], "application/pdf")).isTrue();
        assertThat(MedidasDeFoto.caben(0, 5)).isFalse();
        assertThat(MedidasDeFoto.caben(5, 0)).isFalse();
        assertThat(MedidasDeFoto.caben(5, 8001)).isFalse();
        assertThat(MedidasDeFoto.admite(webp("VP8X", lienzoDe(8000, 3200)), "image/webp"))
                .isFalse();
        assertThat(MedidasDeFoto.admite(webp("VP8X", lienzoDe(10, 8001)), "image/webp"))
                .isFalse();
    }

    private static byte[] webp(String trozo, byte[] datos) {
        var b = ByteBuffer.allocate(20 + datos.length + (datos.length & 1)).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(b.capacity() - 8);
        b.put(("WEBP" + trozo).getBytes(StandardCharsets.US_ASCII))
                .putInt(datos.length)
                .put(datos);
        return b.array();
    }

    private static byte[] lienzoDe(int ancho, int alto) {
        var b = ByteBuffer.allocate(10);
        b.position(4);
        tresBytes(b, ancho - 1);
        tresBytes(b, alto - 1);
        return b.array();
    }

    private static byte[] conPerdida(int ancho, int alto) {
        var b = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN);
        return b.putShort(6, (short) ancho).putShort(8, (short) alto).array();
    }

    private static byte[] sinPerdida(int ancho, int alto) {
        var b = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN);
        return b.put(0, (byte) 0x2F).putInt(1, (ancho - 1) | (alto - 1) << 14).array();
    }

    private static byte[] foto(String formato, int ancho, int alto) throws IOException {
        var salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB), formato, salida);
        return salida.toByteArray();
    }

    private static byte[] lienzo(int ancho, int alto) {
        var b = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(22);
        b.put("WEBPVP8X".getBytes(StandardCharsets.US_ASCII)).putInt(10).putInt(0);
        tresBytes(b, ancho - 1);
        tresBytes(b, alto - 1);
        return b.array();
    }

    private static void tresBytes(ByteBuffer b, int v) {
        b.put((byte) v).put((byte) (v >> 8)).put((byte) (v >> 16));
    }
}
