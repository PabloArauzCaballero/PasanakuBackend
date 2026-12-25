package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.MedidasDeImagen;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.CRC32;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-147 · la bomba de descompresion y el archivo que solo parece una imagen. Bytes SINTETICOS. */
class MedidasDeImagenTest {

    /** El PNG de prueba con otras medidas en su cabecera (y el CRC al dia, para que solo falle por el tamano). */
    private static byte[] pngQueDice(int ancho, int alto) {
        byte[] png = BaseDeSocios.png().clone();
        ByteBuffer b = ByteBuffer.wrap(png);
        b.putInt(16, ancho).putInt(20, alto);
        var crc = new CRC32();
        crc.update(png, 12, 17);
        b.putInt(29, (int) crc.getValue());
        return png;
    }

    /** RIFF + VP8X con ese lienzo + un VP8L de 1x1. */
    private static byte[] webpQueDice(int ancho, int alto) {
        ByteBuffer b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36).put("WEBP".getBytes());
        b.put("VP8X".getBytes()).putInt(10).putInt(0);
        b.put((byte) (ancho - 1)).put((byte) ((ancho - 1) >> 8)).put((byte) ((ancho - 1) >> 16));
        b.put((byte) (alto - 1)).put((byte) ((alto - 1) >> 8)).put((byte) ((alto - 1) >> 16));
        b.put("VP8L".getBytes()).putInt(5).put((byte) 0x2F).putInt(0).put((byte) 0);
        return b.array();
    }

    private static final byte[] WEBP_REAL =
            Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==");

    @Test
    @DisplayName("admite las que se abren: JPEG, PNG y WebP")
    void correctas() {
        assertThat(MedidasDeImagen.admite(ImagenSinMetadatosTest.jpeg(true), TipoRealDeArchivo.JPEG))
                .isTrue();
        assertThat(MedidasDeImagen.admite(BaseDeSocios.png(), TipoRealDeArchivo.PNG))
                .isTrue();
        assertThat(MedidasDeImagen.admite(WEBP_REAL, TipoRealDeArchivo.WEBP)).isTrue();
        assertThat(MedidasDeImagen.admite(webpQueDice(5000, 5000), TipoRealDeArchivo.WEBP))
                .isTrue();
    }

    @Test
    @DisplayName("rechaza por la cabecera, sin decodificar, la que declara demasiados pixeles")
    void bomba() {
        assertThat(MedidasDeImagen.admite(pngQueDice(50_000, 50_000), TipoRealDeArchivo.PNG))
                .isFalse();
        assertThat(MedidasDeImagen.admite(pngQueDice(8_001, 1), TipoRealDeArchivo.PNG))
                .isFalse();
        assertThat(MedidasDeImagen.admite(webpQueDice(5001, 5000), TipoRealDeArchivo.WEBP))
                .isFalse();
        assertThat(MedidasDeImagen.admite(webpQueDice(16_000, 2), TipoRealDeArchivo.WEBP))
                .isFalse();
    }

    @Test
    @DisplayName("rechaza la que tiene la firma de una imagen y no se puede abrir")
    void noDecodifica() {
        byte[] png = BaseDeSocios.png();
        byte[] sinPixeles = png.clone();
        Arrays.fill(sinPixeles, 41, 54, (byte) 0x7F);
        assertThat(MedidasDeImagen.admite(sinPixeles, TipoRealDeArchivo.PNG)).isFalse();
        byte[] jpeg = ImagenSinMetadatosTest.jpeg(false);
        assertThat(MedidasDeImagen.admite(Arrays.copyOf(jpeg, 60), TipoRealDeArchivo.JPEG))
                .isFalse();
        byte[] webp = WEBP_REAL.clone();
        webp[20] = 0;
        assertThat(MedidasDeImagen.admite(webp, TipoRealDeArchivo.WEBP)).isFalse();
        assertThat(MedidasDeImagen.admite(Arrays.copyOf(WEBP_REAL, 12), TipoRealDeArchivo.WEBP))
                .isFalse();
    }
}
