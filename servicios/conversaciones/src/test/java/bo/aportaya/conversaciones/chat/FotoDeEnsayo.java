package bo.aportaya.conversaciones.chat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Fotos y audios SINTETICOS con la estructura real de cada formato; la «ubicacion» es un texto marcador. */
final class FotoDeEnsayo {

    static final String UBICACION = "GPS-16.4955-68.1336";
    private static final byte[] MARCA = UBICACION.getBytes(StandardCharsets.US_ASCII);

    private FotoDeEnsayo() {}

    /** Un JPEG sin metadatos de ese tamano exacto, con contenido no uniforme. */
    static byte[] jpegDe(int bytes) {
        byte[] b = new byte[bytes];
        for (int i = 0; i < bytes; i++) {
            b[i] = (byte) ((i * 2654435761L) >>> 13 & 0x7F); // nunca 0xFF: no aparece una marca en el medio
        }
        byte[] inicio = { // SOI, medidas (SOF0) y barrido: sin medidas no es una foto
            (byte) 0xFF,
            (byte) 0xD8,
            (byte) 0xFF,
            (byte) 0xC0,
            0,
            11,
            8,
            0,
            1,
            0,
            1,
            1,
            1,
            0x11,
            0,
            (byte) 0xFF,
            (byte) 0xDA,
            0,
            8,
            1,
            1,
            0,
            0,
            63,
            0
        };
        System.arraycopy(inicio, 0, b, 0, inicio.length);
        b[bytes - 2] = (byte) 0xFF;
        b[bytes - 1] = (byte) 0xD9;
        return b;
    }

    static byte[] jpegConUbicacion() {
        byte[] limpio = jpegDe(2_000);
        byte[] exif = junta("Exif\0\0".getBytes(StandardCharsets.US_ASCII), MARCA);
        byte[] segmento = ByteBuffer.allocate(4 + exif.length)
                .putShort((short) 0xFFE1)
                .putShort((short) (2 + exif.length))
                .put(exif)
                .array();
        return junta(Arrays.copyOf(limpio, 2), segmento, Arrays.copyOfRange(limpio, 2, limpio.length));
    }

    /** Un JPEG que se abre de verdad, sacado con el telefono de costado (orientacion 6) y con la ubicacion en el EXIF. */
    static byte[] jpegDeCostado() {
        byte[] limpio = jpegQueSeAbre();
        byte[] tiff = ByteBuffer.allocate(26 + MARCA.length)
                .put(new byte[] {'M', 'M', 0, 42})
                .putInt(8)
                .putShort((short) 1)
                .putShort((short) 0x0112)
                .putShort((short) 3)
                .putInt(1)
                .putInt(6 << 16)
                .putInt(0)
                .put(MARCA)
                .array();
        byte[] exif = junta("Exif\0\0".getBytes(StandardCharsets.US_ASCII), tiff);
        byte[] segmento = ByteBuffer.allocate(4 + exif.length)
                .putShort((short) 0xFFE1)
                .putShort((short) (2 + exif.length))
                .put(exif)
                .array();
        return junta(Arrays.copyOf(limpio, 2), segmento, Arrays.copyOfRange(limpio, 2, limpio.length));
    }

    /** La misma imagen, sin metadatos. */
    static byte[] jpegQueSeAbre() {
        var imagen = new java.awt.image.BufferedImage(16, 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 8; x++) {
            imagen.setRGB(x, 1, 0xCC3344);
        }
        var b = new java.io.ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(imagen, "jpg", b);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return b.toByteArray();
    }

    static byte[] pngConUbicacion() {
        byte[] firma = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
        return junta(
                firma, trozo("IHDR", new byte[13]), trozo("eXIf", MARCA), trozo("IDAT", new byte[40]), trozo("IEND"));
    }

    static byte[] webpConUbicacion() {
        byte[] cuerpo = junta(riff("VP8 ", new byte[40]), riff("EXIF", Arrays.copyOf(MARCA, 20)));
        return junta(
                "RIFF".getBytes(StandardCharsets.US_ASCII),
                chico(4 + cuerpo.length),
                "WEBP".getBytes(StandardCharsets.US_ASCII),
                cuerpo);
    }

    /** Un M4A de iPhone con la ubicacion donde la pone un telefono: {@code moov/udta} y {@code moov/meta}. */
    static byte[] m4aConUbicacion() {
        return audioDeTelefono("M4A ", "soun");
    }

    /** @param marca {@code M4A } en iPhone, {@code mp42} en Android. @param pista {@code soun}, o {@code vide} en un video. */
    static byte[] audioDeTelefono(String marca, String pista) {
        byte[] hdlr = junta(new byte[8], pista.getBytes(StandardCharsets.US_ASCII), new byte[13]);
        byte[] sonido = new byte[600];
        Arrays.fill(sonido, (byte) 7);
        return junta(
                caja("ftyp", (marca + "\0\0\0\0isom").getBytes(StandardCharsets.US_ASCII)),
                caja(
                        "moov",
                        junta(
                                caja("mvhd", new byte[100]),
                                caja(
                                        "trak",
                                        junta(
                                                caja("tkhd", new byte[84]),
                                                caja("mdia", caja("hdlr", hdlr)),
                                                caja("udta", MARCA))),
                                caja("udta", caja("\u00a9xyz", MARCA)),
                                caja("meta", MARCA))),
                caja("mdat", sonido));
    }

    static boolean diceDonde(byte[] datos) {
        return new String(datos, StandardCharsets.ISO_8859_1).contains(UBICACION);
    }

    private static byte[] caja(String tipo, byte[] datos) {
        return ByteBuffer.allocate(8 + datos.length)
                .putInt(8 + datos.length)
                .put(tipo.getBytes(StandardCharsets.ISO_8859_1))
                .put(datos)
                .array();
    }

    private static byte[] trozo(String tipo, byte... datos) {
        return ByteBuffer.allocate(12 + datos.length)
                .putInt(datos.length)
                .put(tipo.getBytes(StandardCharsets.US_ASCII))
                .put(datos)
                .array();
    }

    private static byte[] riff(String tipo, byte[] datos) {
        return junta(tipo.getBytes(StandardCharsets.US_ASCII), chico(datos.length), datos);
    }

    private static byte[] chico(int n) {
        return new byte[] {(byte) n, (byte) (n >> 8), (byte) (n >> 16), (byte) (n >> 24)};
    }

    private static byte[] junta(byte[]... partes) {
        var b = new java.io.ByteArrayOutputStream();
        for (byte[] p : partes) {
            b.writeBytes(p);
        }
        return b.toByteArray();
    }
}
