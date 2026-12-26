package bo.aportaya.publicidad.socios;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Un JPEG SINTETICO con y sin metadatos. La pieza que los quita se prueba en {@code comun-dominio}. */
final class FotoConMetadatos {

    private FotoConMetadatos() {}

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
}
