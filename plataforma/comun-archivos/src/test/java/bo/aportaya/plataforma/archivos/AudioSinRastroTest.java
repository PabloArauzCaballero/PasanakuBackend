package bo.aportaya.plataforma.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 285 · un M4A SINTETICO con la estructura real; la «ubicacion» es un texto marcador. */
class AudioSinRastroTest {

    private static final byte[] MARCA = "GPS-16.4955-68.1336".getBytes(StandardCharsets.US_ASCII);

    private static byte[] caja(String tipo, byte[]... partes) {
        var cuerpo = new ByteArrayOutputStream();
        for (byte[] p : partes) {
            cuerpo.writeBytes(p);
        }
        return ByteBuffer.allocate(8 + cuerpo.size())
                .putInt(8 + cuerpo.size())
                .put(tipo.getBytes(StandardCharsets.US_ASCII))
                .put(cuerpo.toByteArray())
                .array();
    }

    private static byte[] m4a() {
        var b = new ByteArrayOutputStream();
        b.writeBytes(caja("ftyp", "M4A ".getBytes(StandardCharsets.US_ASCII)));
        b.writeBytes(caja("moov", caja("mvhd", new byte[20]), caja("trak", caja("meta", MARCA)), caja("udta", MARCA)));
        b.writeBytes(caja("uuid", MARCA));
        b.writeBytes(caja("mdat", new byte[] {1, 2, 3, 4, 5}));
        return b.toByteArray();
    }

    private static String texto(byte[] d) {
        return new String(d, StandardCharsets.ISO_8859_1);
    }

    @Test
    @DisplayName("se van la ubicacion y las etiquetas; el sonido queda en la misma posicion y el original no se toca")
    void limpia() {
        byte[] original = m4a();
        byte[] antes = original.clone();
        byte[] limpio = AudioSinRastro.limpiar(original);
        assertThat(texto(limpio)).doesNotContain("GPS").doesNotContain("udta", "meta", "uuid");
        assertThat(limpio).hasSameSizeAs(original);
        assertThat(texto(limpio).indexOf("mdat")).isEqualTo(texto(original).indexOf("mdat"));
        assertThat(Arrays.copyOfRange(limpio, limpio.length - 5, limpio.length)).containsExactly(1, 2, 3, 4, 5);
        assertThat(original).isEqualTo(antes);
        assertThat(AudioSinRastro.limpiar(limpio)).isEqualTo(limpio);
    }

    @Test
    @DisplayName("limite: tamano de 64 bits y ultima caja «hasta el final»")
    void tamanosEspeciales() {
        byte[] largo = ByteBuffer.allocate(16 + MARCA.length)
                .putInt(1)
                .put("udta".getBytes(StandardCharsets.US_ASCII))
                .putLong(16 + MARCA.length)
                .put(MARCA)
                .array();
        assertThat(texto(AudioSinRastro.limpiar(largo))).doesNotContain("GPS");
        byte[] abierta = caja("udta", MARCA);
        ByteBuffer.wrap(abierta).putInt(0);
        assertThat(texto(AudioSinRastro.limpiar(abierta))).doesNotContain("GPS");
    }

    @Test
    @DisplayName("invalido: cortado en el medio de una caja no revienta y no se admite")
    void cortado() {
        byte[] entero = m4a();
        int hastaElSonido = texto(entero).indexOf("mdat") - 4;
        for (int n = 1; n < entero.length; n++) {
            byte[] parte = Arrays.copyOf(entero, n);
            if (n > hastaElSonido) {
                assertThatThrownBy(() -> AudioSinRastro.limpiar(parte))
                        .as("cortado en %d", n)
                        .isInstanceOf(ErrorDeDominio.class);
            }
        }
    }
}
