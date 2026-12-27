package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Condicion 285 · los bordes de cada formato: lo que hace falta para ver la foto se queda y lo roto no se admite. */
class ImagenSinMetadatosBordesTest {

    private static final byte[] SOI = {(byte) 0xFF, (byte) 0xD8};
    /** Las medidas (SOF0): sin ellas no hay imagen que mostrar. */
    private static final byte[] CUADRO = segmento(0xC0, new byte[] {8, 0, 1, 0, 1, 1, 1, 0x11, 0});
    /** Barrido con un 0xFF de datos (FF00), un reinicio (FFD0) y relleno (FFFF) antes del fin. */
    private static final byte[] BARRIDO = {
        (byte) 0xFF,
        (byte) 0xDA,
        0,
        4,
        1,
        1,
        9,
        (byte) 0xFF,
        0,
        9,
        (byte) 0xFF,
        (byte) 0xD0,
        9,
        (byte) 0xFF,
        (byte) 0xFF,
        (byte) 0xD9
    };

    private static byte[] junta(byte[]... partes) {
        var b = new ByteArrayOutputStream();
        for (byte[] p : partes) {
            b.writeBytes(p);
        }
        return b.toByteArray();
    }

    private static byte[] ascii(String t) {
        return t.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] segmento(int marca, byte[] datos) {
        return ByteBuffer.allocate(4 + datos.length)
                .put((byte) 0xFF)
                .put((byte) marca)
                .putShort((short) (2 + datos.length))
                .put(datos)
                .array();
    }

    private static byte[] exif(ByteOrder orden, int etiqueta, int valor) {
        return segmento(
                0xE1,
                junta(
                        ascii("Exif\0\0"),
                        ByteBuffer.allocate(26)
                                .order(orden)
                                .put(ascii(orden == ByteOrder.LITTLE_ENDIAN ? "II" : "MM"))
                                .putShort((short) 42)
                                .putInt(8)
                                .putShort((short) 1)
                                .putShort((short) etiqueta)
                                .putShort((short) 3)
                                .putInt(1)
                                .putShort((short) valor)
                                .array()));
    }

    private static String limpio(byte[]... partes) {
        return new String(
                ImagenSinMetadatos.de(junta(partes), "image/jpeg").orElseThrow(), StandardCharsets.ISO_8859_1);
    }

    @Test
    @DisplayName("JPEG: se quedan JFIF, el perfil de color y Adobe; se va lo que se les parece; el barrido sale entero")
    void loQueSeQueda() {
        String r = limpio(
                SOI,
                segmento(0xE0, ascii("JFIF")),
                segmento(0xE2, ascii("ICC_PROFILE\0color")),
                segmento(0xE2, ascii("MPF-miniatura")),
                segmento(0xE2, ascii("x")),
                segmento(0xEE, ascii("Adobe")),
                new byte[] {(byte) 0xFF}, // relleno antes de una marca
                segmento(0xE5, ascii("fabricante")),
                CUADRO,
                BARRIDO);
        assertThat(r).contains("JFIF", "ICC_PROFILE", "Adobe").doesNotContain("MPF", "fabricante");
        assertThat(ascii(r)).endsWith(BARRIDO);
    }

    static Stream<Arguments> orientaciones() {
        return Stream.of(
                Arguments.of("girada, bytes altos primero", exif(ByteOrder.BIG_ENDIAN, 0x0112, 8), true),
                Arguments.of("girada, bytes bajos primero", exif(ByteOrder.LITTLE_ENDIAN, 0x0112, 3), true),
                Arguments.of("derecha", exif(ByteOrder.BIG_ENDIAN, 0x0112, 1), false),
                Arguments.of("valor cero", exif(ByteOrder.BIG_ENDIAN, 0x0112, 0), false),
                Arguments.of("valor imposible", exif(ByteOrder.BIG_ENDIAN, 0x0112, 9), false),
                Arguments.of("sin orientacion", exif(ByteOrder.BIG_ENDIAN, 0x010F, 6), false),
                Arguments.of("EXIF roto", segmento(0xE1, ascii("Exif\0\0MM")), false));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("orientaciones")
    @DisplayName("JPEG: solo una orientacion valida vuelve; un EXIF ilegible no invalida la foto")
    void orientacion(String caso, byte[] exif, boolean vuelve) {
        assertThat(limpio(SOI, exif, CUADRO, BARRIDO).contains("Exif")).isEqualTo(vuelve);
    }

    static Stream<Arguments> rotas() {
        byte[] pngNegativo = junta(
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, new byte[] {-1, -1, -1, -1}, ascii("IHDR"));
        return Stream.of(
                Arguments.of("image/jpeg", junta(SOI, new byte[] {1, 2, 3, 4})),
                Arguments.of("image/jpeg", junta(SOI, new byte[] {(byte) 0xFF, (byte) 0xE0, 0, 1, 0, 0})),
                Arguments.of("image/jpeg", junta(SOI, new byte[] {(byte) 0xFF, (byte) 0xE0, 9, 9, 0, 0})),
                Arguments.of("image/png", pngNegativo),
                Arguments.of("image/webp", webp(4, new byte[0])),
                Arguments.of("image/webp", webp(900, new byte[20])),
                Arguments.of("image/webp", webp(16, junta(ascii("VP8 "), new byte[] {-1, -1, -1, -1}, new byte[4]))),
                Arguments.of("image/webp", webp(16, junta(ascii("VP8 "), new byte[] {99, 0, 0, 0}, new byte[4]))));
    }

    @ParameterizedTest(name = "{0} {index}")
    @MethodSource("rotas")
    @DisplayName("invalido: un largo que no cierra no se admite, en ningun formato")
    void largosQueNoCierran(String tipo, byte[] datos) {
        assertThat(ImagenSinMetadatos.de(datos, tipo)).isEmpty();
    }

    @Test
    @DisplayName("WebP: el ultimo trozo impar sin relleno se conserva")
    void webpImpar() {
        byte[] sin = webp(15, junta(ascii("VP8 "), new byte[] {3, 0, 0, 0}, new byte[] {7, 7, 7}));
        assertThat(ImagenSinMetadatos.de(sin, "image/webp").orElseThrow()).isEqualTo(sin);
    }

    private static byte[] webp(int declarado, byte[] cuerpo) {
        byte[] largo = ByteBuffer.allocate(4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(declarado)
                .array();
        return Arrays.copyOf(junta(ascii("RIFF"), largo, ascii("WEBP"), cuerpo), 12 + cuerpo.length);
    }
}
