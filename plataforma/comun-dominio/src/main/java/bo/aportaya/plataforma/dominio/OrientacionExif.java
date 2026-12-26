package bo.aportaya.plataforma.dominio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

/** La orientacion de una foto: la lee de su EXIF y arma, para cada formato, un EXIF que lleva solo eso. */
final class OrientacionExif {

    private static final byte[] FIRMA = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
    private static final int ETIQUETA = 0x0112;

    private OrientacionExif() {}

    /** De 1 a 8 si el segmento APP1 de un JPEG es un EXIF que la trae; 0 si no. */
    static int deSegmento(byte[] d, int desde, int hasta) {
        return ImagenSinMetadatos.empiezaEn(d, desde, FIRMA) ? leer(d, desde + FIRMA.length, hasta) : 0;
    }

    /** Lo mismo para el trozo de un PNG o un WebP, que va sin la firma; algunos programas la escriben igual. */
    static int deTrozo(byte[] d, int desde, int hasta) {
        return leer(d, ImagenSinMetadatos.empiezaEn(d, desde, FIRMA) ? desde + FIRMA.length : desde, hasta);
    }

    private static int leer(byte[] d, int desde, int hasta) {
        try {
            ByteBuffer b = ByteBuffer.wrap(d, desde, hasta - desde).slice();
            b.order(b.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            int ifd = b.getInt(4);
            int entradas = b.getShort(ifd) & 0xFFFF;
            for (int n = 0; n < entradas; n++) {
                int e = ifd + 2 + 12 * n;
                if ((b.getShort(e) & 0xFFFF) == ETIQUETA) {
                    int valor = b.getShort(e + 8);
                    return valor >= 1 && valor <= 8 ? valor : 0;
                }
            }
            return 0;
        } catch (IndexOutOfBoundsException exifRoto) {
            return 0; // el EXIF se descarta igual; una orientacion ilegible no invalida la foto
        }
    }

    static byte[] segmento(int valor) {
        byte[] tiff = tiff(valor);
        return ByteBuffer.allocate(4 + FIRMA.length + tiff.length)
                .putShort((short) 0xFFE1)
                .putShort((short) (2 + FIRMA.length + tiff.length))
                .put(FIRMA)
                .put(tiff)
                .array();
    }

    static byte[] trozoPng(int valor) {
        byte[] tiff = tiff(valor);
        byte[] trozo = ByteBuffer.allocate(12 + tiff.length)
                .putInt(tiff.length)
                .put("eXIf".getBytes(StandardCharsets.US_ASCII))
                .put(tiff)
                .array();
        var suma = new CRC32();
        suma.update(Arrays.copyOfRange(trozo, 4, 8 + tiff.length));
        ByteBuffer.wrap(trozo).putInt(8 + tiff.length, (int) suma.getValue());
        return trozo;
    }

    static byte[] trozoWebp(int valor) {
        byte[] tiff = tiff(valor);
        return ByteBuffer.allocate(8 + tiff.length)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put("EXIF".getBytes(StandardCharsets.US_ASCII))
                .putInt(tiff.length)
                .put(tiff)
                .array();
    }

    /** Una sola entrada: la orientacion. */
    private static byte[] tiff(int valor) {
        return ByteBuffer.allocate(26)
                .put(new byte[] {'M', 'M', 0, 42})
                .putInt(8)
                .putShort((short) 1)
                .putShort((short) ETIQUETA)
                .putShort((short) 3)
                .putInt(1)
                .putShort((short) valor)
                .putShort((short) 0)
                .putInt(0)
                .array();
    }
}
