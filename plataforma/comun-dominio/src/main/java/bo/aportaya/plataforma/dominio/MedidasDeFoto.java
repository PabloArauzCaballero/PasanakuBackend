package bo.aportaya.plataforma.dominio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * El tope de medidas de una foto, leidas de su cabecera sin decodificarla (no reserva memoria por pixel). Es el mismo de
 * las fotos de producto. Una cabecera que no se puede leer no se juzga aca: de que sea una foto se ocupa otro control.
 */
public final class MedidasDeFoto {

    /** 25 millones de pixeles: el doble de la foto de un telefono comun. */
    public static final long PIXELES_ADMITIDOS = 25_000_000L;

    public static final int LADO_ADMITIDO = 8_000;

    private MedidasDeFoto() {}

    public static boolean caben(long ancho, long alto) {
        return ancho > 0
                && alto > 0
                && ancho <= LADO_ADMITIDO
                && alto <= LADO_ADMITIDO
                && ancho * alto <= PIXELES_ADMITIDOS;
    }

    private static boolean entra(long ancho, long alto) {
        return ancho <= LADO_ADMITIDO && alto <= LADO_ADMITIDO && ancho * alto <= PIXELES_ADMITIDOS;
    }

    /** Falso solo si la cabecera dice que se pasa. */
    public static boolean admite(byte[] datos, String tipo) {
        try {
            return "image/webp".equals(tipo) ? webp(datos) : porCabecera(datos, tipo);
        } catch (IOException | RuntimeException ilegible) {
            return true;
        }
    }

    private static boolean porCabecera(byte[] datos, String tipo) throws IOException {
        var lectores = ImageIO.getImageReadersByMIMEType(tipo);
        if (!lectores.hasNext()) {
            return true;
        }
        var lector = lectores.next();
        try (var flujo = new MemoryCacheImageInputStream(new ByteArrayInputStream(datos))) {
            lector.setInput(flujo, true, true);
            return entra(lector.getWidth(0), lector.getHeight(0));
        } finally {
            lector.dispose();
        }
    }

    /** El lienzo ({@code VP8X}) y cada imagen de primer nivel. */
    private static boolean webp(byte[] d) {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        int i = 12;
        while (i + 8 <= d.length) {
            String trozo = new String(d, i, 4, StandardCharsets.US_ASCII);
            int largo = b.getInt(i + 4);
            int en = i + 8;
            if (largo < 0 || largo > d.length - en) {
                return true;
            }
            boolean cabe =
                    switch (trozo) {
                        case "VP8X" -> entra(1L + tresBytes(b, en + 4), 1L + tresBytes(b, en + 7));
                        case "VP8 " -> entra(b.getShort(en + 6) & 0x3FFF, b.getShort(en + 8) & 0x3FFF);
                        case "VP8L" -> {
                            int m = b.getInt(en + 1);
                            yield entra(1L + (m & 0x3FFF), 1L + ((m >> 14) & 0x3FFF));
                        }
                        default -> true;
                    };
            if (!cabe) {
                return false;
            }
            i = en + largo + (largo & 1);
        }
        return true;
    }

    private static int tresBytes(ByteBuffer b, int en) {
        return (b.get(en) & 0xFF) | (b.get(en + 1) & 0xFF) << 8 | (b.get(en + 2) & 0xFF) << 16;
    }
}
