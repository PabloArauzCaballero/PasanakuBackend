package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Condicion 111 · la orientacion sobrevive en los tres formatos y lo que no trae imagen no es una foto. SINTETICAS. */
class ImagenSinMetadatosOrientacionTest {

    private static final String MARCA = "GPS-16.4955-68.1336";
    /** VP8X con banderas de EXIF y XMP; las medidas no se miran. */
    private static final byte[] VP8X = trozo("VP8X", new byte[] {0x0C, 0, 0, 0, 7, 0, 0, 5, 0, 0});

    private static final byte[] VP8 = trozo("VP8 ", new byte[] {1, 2, 3, 4});

    private static byte[] ascii(String t) {
        return t.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] junta(byte[]... partes) {
        var b = new ByteArrayOutputStream();
        for (byte[] p : partes) {
            b.writeBytes(p);
        }
        return b.toByteArray();
    }

    /** Un EXIF con una entrada y la ubicacion marcada al final. */
    private static byte[] tiff(int etiqueta, int valor) {
        return ByteBuffer.allocate(26 + MARCA.length())
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(new byte[] {'I', 'I', 42, 0})
                .putInt(8)
                .putShort((short) 1)
                .putShort((short) etiqueta)
                .putShort((short) 3)
                .putInt(1)
                .putInt(valor)
                .putInt(0)
                .put(ascii(MARCA))
                .array();
    }

    private static byte[] codificar(String formato) {
        try {
            var b = new ByteArrayOutputStream();
            var imagen = new BufferedImage(8, 6, BufferedImage.TYPE_INT_RGB);
            imagen.setRGB(3, 3, 0xCC3344);
            ImageIO.write(imagen, formato, b);
            return b.toByteArray();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static byte[] jpeg(byte[]... exifs) {
        byte[] foto = codificar("jpg");
        byte[] r = Arrays.copyOf(foto, 2);
        for (byte[] e : exifs) {
            byte[] datos = junta(ascii("Exif\0\0"), e);
            r = junta(r, new byte[] {(byte) 0xFF, (byte) 0xE1, 0, (byte) (datos.length + 2)}, datos);
        }
        return junta(r, Arrays.copyOfRange(foto, 2, foto.length));
    }

    private static byte[] trozoPng(String tipo, byte[] datos) {
        byte[] cuerpo = junta(ascii(tipo), datos);
        var suma = new CRC32();
        suma.update(cuerpo);
        return ByteBuffer.allocate(8 + cuerpo.length)
                .putInt(datos.length)
                .put(cuerpo)
                .putInt((int) suma.getValue())
                .array();
    }

    private static byte[] trozo(String tipo, byte[] datos) {
        return ByteBuffer.allocate(8 + datos.length + (datos.length & 1))
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(ascii(tipo))
                .putInt(datos.length)
                .put(datos)
                .array();
    }

    private static byte[] webp(byte[]... trozos) {
        byte[] cuerpo = junta(trozos);
        return ByteBuffer.allocate(12 + cuerpo.length)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(ascii("RIFF"))
                .putInt(4 + cuerpo.length)
                .put(ascii("WEBP"))
                .put(cuerpo)
                .array();
    }

    private static String limpia(byte[] foto, String tipo) {
        byte[] r = ImagenSinMetadatos.de(foto, tipo).orElseThrow();
        assertThat(new String(r, StandardCharsets.ISO_8859_1)).doesNotContain(MARCA);
        assertThat(ImagenSinMetadatos.de(r, tipo)).as("limpiar dos veces").contains(r);
        return HexFormat.of().formatHex(r);
    }

    /** El EXIF que tiene que quedar: una sola entrada con esa orientacion. */
    private static String solo(int orientacion) {
        return "4d4d002a000000080001011200030000000100%02x000000000000".formatted(orientacion);
    }

    static Stream<Arguments> dosBloques() {
        byte[] sin = tiff(0x010F, 1);
        return Stream.of(
                Arguments.of("gira el primero y el segundo no dice", jpeg(tiff(0x0112, 6), sin), 6),
                Arguments.of("el primero no dice y gira el segundo", jpeg(sin, tiff(0x0112, 8)), 8),
                Arguments.of("dicen distinto: vale el primero", jpeg(tiff(0x0112, 6), tiff(0x0112, 3)), 6),
                Arguments.of("el primero trae un valor imposible", jpeg(tiff(0x0112, 9), tiff(0x0112, 3)), 3));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dosBloques")
    @DisplayName("JPEG con dos EXIF: vale la orientacion del primero que la trae")
    void dosExif(String caso, byte[] foto, int esperada) {
        assertThat(limpia(foto, "image/jpeg")).containsOnlyOnce(solo(esperada));
    }

    @Test
    @DisplayName("JPEG con dos EXIF: si el primero dice que esta derecha, el segundo no la gira")
    void derechaEnElPrimero() {
        byte[] foto = jpeg(tiff(0x0112, 1), tiff(0x0112, 6));
        assertThat(ImagenSinMetadatos.de(foto, "image/jpeg")).contains(codificar("jpg"));
    }

    @Test
    @DisplayName("PNG de costado: queda su orientacion, sola, antes de la imagen, y se abre con los mismos pixeles")
    void pngDeCostado() throws IOException {
        byte[] png = codificar("png");
        byte[] cabeza = Arrays.copyOf(png, 33);
        byte[] resto = Arrays.copyOfRange(png, 33, png.length);
        byte[] fin = trozoPng("IEND", new byte[0]);
        byte[] sinFin = Arrays.copyOf(resto, resto.length - fin.length);
        for (byte[] foto : new byte[][] {
            junta(cabeza, trozoPng("eXIf", tiff(0x0112, 6)), resto),
            junta(cabeza, trozoPng("eXIf", junta(ascii("Exif\0\0"), tiff(0x0112, 6))), resto),
            junta(cabeza, sinFin, trozoPng("eXIf", tiff(0x0112, 6)), fin)
        }) {
            String r = limpia(foto, "image/png");
            // El trozo entero, con su suma de control: con una equivocada, un lector estricto lo descarta.
            byte[] esperado = trozoPng("eXIf", HexFormat.of().parseHex(solo(6)));
            assertThat(r.substring(66)).startsWith(HexFormat.of().formatHex(esperado));
            var vista = ImageIO.read(new ByteArrayInputStream(HexFormat.of().parseHex(r)));
            assertThat(vista.getRGB(3, 3) & 0xFFFFFF).isEqualTo(0xCC3344);
        }
        byte[] derecha = junta(cabeza, trozoPng("eXIf", tiff(0x0112, 1)), resto);
        assertThat(ImagenSinMetadatos.de(derecha, "image/png")).contains(png);
    }

    @Test
    @DisplayName("WebP de costado: queda su orientacion, sola, al final, con su bandera y sin la de XMP")
    void webpDeCostado() {
        byte[] foto = webp(VP8X, VP8, trozo("EXIF", tiff(0x0112, 6)), trozo("XMP ", ascii(MARCA)));
        String r = limpia(foto, "image/webp");
        assertThat(r).endsWith("455849461a000000" + solo(6));
        byte[] datos = HexFormat.of().parseHex(r);
        assertThat(datos[20]).as("solo la bandera de EXIF").isEqualTo((byte) 0x08);
        assertThat(ByteBuffer.wrap(datos).order(ByteOrder.LITTLE_ENDIAN).getInt(4))
                .isEqualTo(datos.length - 8);
        // Sin VP8X ningun visor mira el EXIF: se va entero.
        assertThat(ImagenSinMetadatos.de(webp(VP8, trozo("EXIF", tiff(0x0112, 6))), "image/webp"))
                .contains(webp(VP8));
    }

    @Test
    @DisplayName("WebP con dos EXIF antes de una imagen impar sin relleno: vale el primero y el tamano cierra")
    void webpConDosExif() {
        byte[] impar = Arrays.copyOf(trozo("VP8 ", new byte[] {1, 2, 3}), 11);
        byte[] foto = webp(VP8X, trozo("EXIF", tiff(0x0112, 8)), trozo("EXIF", tiff(0x0112, 3)), impar);
        String r = limpia(foto, "image/webp");
        assertThat(r).endsWith("01020300" + "455849461a000000" + solo(8));
    }

    /** Un JPEG con esos segmentos (marca y ocho bytes cada uno) y, si se pide, un barrido. */
    private static byte[] segmentos(boolean barrido, int... marcas) {
        byte[] r = {(byte) 0xFF, (byte) 0xD8};
        for (int m : marcas) {
            r = junta(r, new byte[] {(byte) 0xFF, (byte) m, 0, 8, 0, 0, 0, 0, 0, 0});
        }
        byte[] fin = {(byte) 0xFF, (byte) 0xD9};
        return barrido ? junta(r, new byte[] {(byte) 0xFF, (byte) 0xDA, 0, 4, 1, 1, 9}, fin) : junta(r, fin);
    }

    static Stream<Arguments> sinImagen() {
        byte[] png = codificar("png");
        byte[] exif = tiff(0x0112, 6);
        return Stream.of(
                Arguments.of("JPEG vacio", "image/jpeg", segmentos(false)),
                Arguments.of("JPEG sin medidas", "image/jpeg", segmentos(true)),
                Arguments.of("JPEG con medidas y sin barrido", "image/jpeg", segmentos(false, 0xC0)),
                Arguments.of("JPEG con tablas y sin medidas", "image/jpeg", segmentos(true, 0xC4, 0xC8, 0xCC, 0xDB)),
                Arguments.of(
                        "PNG con la imagen vacia",
                        "image/png",
                        junta(Arrays.copyOf(png, 33), trozoPng("IDAT", new byte[0]), trozoPng("IEND", new byte[0]))),
                Arguments.of(
                        "PNG sin cabecera",
                        "image/png",
                        junta(Arrays.copyOf(png, 8), trozoPng("IDAT", new byte[] {1}), trozoPng("IEND", new byte[0]))),
                Arguments.of(
                        "PNG sin imagen",
                        "image/png",
                        junta(Arrays.copyOf(png, 33), trozoPng("eXIf", exif), trozoPng("IEND", new byte[0]))),
                Arguments.of("WebP solo con EXIF", "image/webp", webp(trozo("EXIF", exif))),
                Arguments.of("WebP con cabecera y EXIF", "image/webp", webp(VP8X, trozo("EXIF", exif))),
                Arguments.of("WebP con la imagen vacia", "image/webp", webp(VP8X, trozo("VP8 ", new byte[0]))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sinImagen")
    @DisplayName("invalido: un archivo bien armado pero sin imagen adentro no es una foto")
    void noEsUnaFoto(String caso, String tipo, byte[] datos) {
        assertThat(ImagenSinMetadatos.de(datos, tipo)).isEmpty();
    }
}
