package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.ImagenSinMetadatos;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-147 · los metadatos no llegan al almacen. Imagenes SINTETICAS generadas aca; el «GPS» es un texto marcador. */
class ImagenSinMetadatosTest {

    private static final String MARCA = "GPS-16.4955-68.1336";

    /** Un JPEG real de 8x6; con {@code conExif}, girado (orientacion 6), con la marca en EXIF y comentario, y con cola. */
    static byte[] jpeg(boolean conExif) {
        byte[] limpio = codificar("jpg");
        if (!conExif) {
            return limpio;
        }
        byte[] tiff = ByteBuffer.allocate(26 + MARCA.length())
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(new byte[] {'I', 'I', 42, 0})
                .putInt(8)
                .putShort((short) 1)
                .putShort((short) 0x0112)
                .putShort((short) 3)
                .putInt(1)
                .putInt(6)
                .putInt(0)
                .put(MARCA.getBytes(StandardCharsets.US_ASCII))
                .array();
        var b = new ByteArrayOutputStream();
        b.write(limpio, 0, 2);
        segmento(b, 0xE1, unir("Exif\0\0".getBytes(StandardCharsets.US_ASCII), tiff));
        segmento(b, 0xE1, ("http://ns.adobe.com/xap/1.0/\0" + MARCA).getBytes(StandardCharsets.US_ASCII));
        segmento(b, 0xED, MARCA.getBytes(StandardCharsets.US_ASCII));
        segmento(b, 0xFE, MARCA.getBytes(StandardCharsets.US_ASCII));
        b.write(limpio, 2, limpio.length - 2);
        b.writeBytes(MARCA.getBytes(StandardCharsets.US_ASCII)); // despues del fin de la imagen
        return b.toByteArray();
    }

    private static void segmento(ByteArrayOutputStream b, int marca, byte[] datos) {
        b.write(0xFF);
        b.write(marca);
        b.write((datos.length + 2) >> 8);
        b.write((datos.length + 2) & 0xFF);
        b.writeBytes(datos);
    }

    private static byte[] unir(byte[] a, byte[] c) {
        byte[] r = Arrays.copyOf(a, a.length + c.length);
        System.arraycopy(c, 0, r, a.length, c.length);
        return r;
    }

    private static byte[] codificar(String formato) {
        try {
            var imagen = new BufferedImage(8, 6, BufferedImage.TYPE_INT_RGB);
            imagen.setRGB(3, 3, 0xCC3344);
            var b = new ByteArrayOutputStream();
            ImageIO.write(imagen, formato, b);
            return b.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean tieneMarca(byte[] datos) {
        return new String(datos, StandardCharsets.ISO_8859_1).contains(MARCA);
    }

    @Test
    @DisplayName("JPEG: se van EXIF, XMP, IPTC, comentario y la cola; quedan los mismos pixeles y la orientacion")
    void jpegLimpio() throws IOException {
        byte[] sucio = jpeg(true);
        assertThat(tieneMarca(sucio)).isTrue();
        byte[] limpio = ImagenSinMetadatos.de(sucio, TipoRealDeArchivo.JPEG).orElseThrow();
        assertThat(tieneMarca(limpio)).isFalse();
        var antes = ImageIO.read(new ByteArrayInputStream(jpeg(false)));
        var despues = ImageIO.read(new ByteArrayInputStream(limpio));
        assertThat(despues.getWidth()).isEqualTo(8);
        assertThat(despues.getRGB(0, 0, 8, 6, null, 0, 8)).isEqualTo(antes.getRGB(0, 0, 8, 6, null, 0, 8));
        // El EXIF que queda tiene una sola entrada: orientacion = 6.
        assertThat(new String(limpio, 6, 6, StandardCharsets.ISO_8859_1)).isEqualTo("Exif\0\0");
        assertThat(ByteBuffer.wrap(limpio).getShort(12 + 8)).isEqualTo((short) 1);
        assertThat(ByteBuffer.wrap(limpio).getShort(12 + 18)).isEqualTo((short) 6);
        // Volver a limpiar no cambia nada: la orientacion sobrevive.
        assertThat(ImagenSinMetadatos.de(limpio, TipoRealDeArchivo.JPEG)).contains(limpio);
        assertThat(ImagenSinMetadatos.de(jpeg(false), TipoRealDeArchivo.JPEG)).contains(jpeg(false));
    }

    @Test
    @DisplayName("PNG: se van los textos, el EXIF y la cola; quedan los pixeles")
    void pngLimpio() throws IOException {
        byte[] png = codificar("png");
        var b = new ByteArrayOutputStream();
        b.write(png, 0, 33); // firma + IHDR
        for (String tipo : new String[] {"tEXt", "eXIf", "iTXt"}) {
            byte[] datos = MARCA.getBytes(StandardCharsets.US_ASCII);
            var crc = new CRC32();
            crc.update(tipo.getBytes(StandardCharsets.US_ASCII));
            crc.update(datos);
            b.writeBytes(ByteBuffer.allocate(12 + datos.length)
                    .putInt(datos.length)
                    .put(tipo.getBytes(StandardCharsets.US_ASCII))
                    .put(datos)
                    .putInt((int) crc.getValue())
                    .array());
        }
        b.write(png, 33, png.length - 33);
        b.writeBytes(MARCA.getBytes(StandardCharsets.US_ASCII));
        byte[] limpio =
                ImagenSinMetadatos.de(b.toByteArray(), TipoRealDeArchivo.PNG).orElseThrow();
        assertThat(tieneMarca(limpio)).isFalse();
        assertThat(ImageIO.read(new ByteArrayInputStream(limpio)).getRGB(3, 3) & 0xFFFFFF)
                .isEqualTo(0xCC3344);
    }

    @Test
    @DisplayName("WebP: se van EXIF y XMP, se apagan sus banderas y el tamano declarado cierra")
    void webpLimpio() {
        byte[] vp8x = {0x0C, 0, 0, 0, 7, 0, 0, 5, 0, 0};
        byte[] cuerpo = unir(
                unir(trozo("VP8X", vp8x), trozo("VP8 ", new byte[] {1, 2, 3})),
                unir(
                        trozo("EXIF", MARCA.getBytes(StandardCharsets.US_ASCII)),
                        trozo("XMP ", MARCA.getBytes(StandardCharsets.US_ASCII))));
        byte[] webp = ByteBuffer.allocate(12 + cuerpo.length)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".getBytes(StandardCharsets.US_ASCII))
                .putInt(4 + cuerpo.length)
                .put("WEBP".getBytes(StandardCharsets.US_ASCII))
                .put(cuerpo)
                .array();
        byte[] limpio = ImagenSinMetadatos.de(webp, TipoRealDeArchivo.WEBP).orElseThrow();
        assertThat(tieneMarca(limpio)).isFalse();
        assertThat(limpio[20]).as("banderas de VP8X").isZero();
        assertThat(ByteBuffer.wrap(limpio).order(ByteOrder.LITTLE_ENDIAN).getInt(4))
                .isEqualTo(limpio.length - 8);
        assertThat(TipoRealDeArchivo.de(limpio)).contains(TipoRealDeArchivo.WEBP);
    }

    private static byte[] trozo(String tipo, byte[] datos) {
        return ByteBuffer.allocate(8 + datos.length + (datos.length & 1))
                .order(ByteOrder.LITTLE_ENDIAN)
                .put(tipo.getBytes(StandardCharsets.US_ASCII))
                .putInt(datos.length)
                .put(datos)
                .array();
    }

    @Test
    @DisplayName("invalido: cortado en cualquier byte no revienta; sin fin de imagen no se admite")
    void cortados() {
        for (byte[] entero : new byte[][] {jpeg(true), codificar("png")}) {
            String tipo = TipoRealDeArchivo.de(entero).orElseThrow();
            byte[] limpio = ImagenSinMetadatos.de(entero, tipo).orElseThrow();
            for (int n = 4; n < limpio.length; n++) {
                assertThat(ImagenSinMetadatos.de(Arrays.copyOf(limpio, n), tipo))
                        .as("%s cortado en %d", tipo, n)
                        .isEmpty();
            }
        }
        assertThat(ImagenSinMetadatos.de(new byte[] {'%', 'P', 'D', 'F'}, TipoRealDeArchivo.PDF))
                .isEmpty();
    }
}
