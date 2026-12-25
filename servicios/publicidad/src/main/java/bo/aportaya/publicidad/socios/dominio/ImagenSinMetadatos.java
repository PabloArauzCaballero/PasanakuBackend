package bo.aportaya.publicidad.socios.dominio;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/**
 * Quita los metadatos de una foto antes de guardarla: una foto de telefono lleva la ubicacion GPS, el modelo y la fecha,
 * y la tienda la publica. Copia solo lo necesario para verla (lista de lo que SE QUEDA, no de lo que se saca) y corta lo
 * que venga despues del fin de la imagen. De un JPEG conserva la orientacion, sola, porque sin ella la foto se ve girada.
 * No recomprime. Vacio si la estructura no cierra: un archivo asi no se admite.
 */
public final class ImagenSinMetadatos {

    private static final Set<String> PNG_SE_QUEDA = Set.of(
            "IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "sBIT", "bKGD", "pHYs", "acTL",
            "fcTL", "fdAT");
    private static final Set<String> WEBP_SE_QUEDA = Set.of("VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP");
    private static final byte[] EXIF = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ICC = "ICC_PROFILE\0".getBytes(StandardCharsets.US_ASCII);
    private static final int ORIENTACION = 0x0112;

    private ImagenSinMetadatos() {}

    public static Optional<byte[]> de(byte[] datos, String tipo) {
        try {
            return switch (tipo) {
                case TipoRealDeArchivo.JPEG -> jpeg(datos);
                case TipoRealDeArchivo.PNG -> png(datos);
                case TipoRealDeArchivo.WEBP -> webp(datos);
                default -> Optional.empty();
            };
        } catch (IndexOutOfBoundsException | java.nio.BufferUnderflowException | IllegalArgumentException truncado) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ JPEG

    private static Optional<byte[]> jpeg(byte[] d) {
        var cuerpo = new ByteArrayOutputStream(d.length);
        int orientacion = 1;
        int i = 2;
        while (true) {
            if ((d[i] & 0xFF) != 0xFF) {
                return Optional.empty();
            }
            int marca = d[i + 1] & 0xFF;
            if (marca == 0xFF) {
                i++; // relleno
                continue;
            }
            if (marca == 0xD9) {
                break;
            }
            int largo = 2 + u16(d, i + 2);
            if (largo < 4 || i + largo > d.length) {
                return Optional.empty();
            }
            if (marca == 0xE1 && empiezaEn(d, i + 4, EXIF)) {
                orientacion = orientacion(d, i + 10, i + largo);
            }
            if (seQueda(d, i, marca)) {
                cuerpo.write(d, i, largo);
            }
            i += largo;
            if (marca == 0xDA) {
                int fin = finDelBarrido(d, i);
                cuerpo.write(d, i, fin - i);
                i = fin;
            }
        }
        var salida = new ByteArrayOutputStream(d.length);
        salida.write(0xFF);
        salida.write(0xD8);
        if (orientacion > 1) {
            salida.writeBytes(soloOrientacion(orientacion));
        }
        salida.writeBytes(cuerpo.toByteArray());
        salida.write(0xFF);
        salida.write(0xD9);
        return Optional.of(salida.toByteArray());
    }

    /** Las tablas y el barrido, JFIF, el perfil de color y la marca de Adobe (sin ella los colores CMYK se invierten). */
    private static boolean seQueda(byte[] d, int i, int marca) {
        boolean aplicacion = marca >= 0xE0 && marca <= 0xEF;
        if (!aplicacion) {
            return marca != 0xFE;
        }
        return marca == 0xE0 || marca == 0xEE || (marca == 0xE2 && empiezaEn(d, i + 4, ICC));
    }

    /** El barrido termina en la primera marca que no es relleno (FF00) ni reinicio (D0..D7). */
    private static int finDelBarrido(byte[] d, int desde) {
        int i = desde;
        while (true) {
            if ((d[i] & 0xFF) == 0xFF) {
                int m = d[i + 1] & 0xFF;
                if (m != 0x00 && m != 0xFF && (m < 0xD0 || m > 0xD7)) {
                    return i;
                }
            }
            i++;
        }
    }

    private static int orientacion(byte[] d, int tiff, int fin) {
        try {
            ByteBuffer b = ByteBuffer.wrap(d, tiff, fin - tiff).slice();
            b.order(b.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            int ifd = b.getInt(4);
            int entradas = b.getShort(ifd) & 0xFFFF;
            for (int n = 0; n < entradas; n++) {
                int e = ifd + 2 + 12 * n;
                if ((b.getShort(e) & 0xFFFF) == ORIENTACION) {
                    int valor = b.getShort(e + 8);
                    return valor >= 1 && valor <= 8 ? valor : 1;
                }
            }
            return 1;
        } catch (IndexOutOfBoundsException exifRoto) {
            return 1; // el EXIF se descarta igual; una orientacion ilegible no invalida la foto
        }
    }

    /** Un EXIF con una sola entrada: la orientacion. */
    private static byte[] soloOrientacion(int valor) {
        return ByteBuffer.allocate(36)
                .putShort((short) 0xFFE1)
                .putShort((short) 34)
                .put(EXIF)
                .put(new byte[] {'M', 'M', 0, 42})
                .putInt(8)
                .putShort((short) 1)
                .putShort((short) ORIENTACION)
                .putShort((short) 3)
                .putInt(1)
                .putShort((short) valor)
                .putShort((short) 0)
                .putInt(0)
                .array();
    }

    // ------------------------------------------------------------------ PNG y WebP

    private static Optional<byte[]> png(byte[] d) {
        var salida = new ByteArrayOutputStream(d.length);
        salida.write(d, 0, 8);
        int i = 8;
        while (true) {
            int largo = ByteBuffer.wrap(d, i, 4).getInt();
            String tipo = new String(d, i + 4, 4, StandardCharsets.US_ASCII);
            if (largo < 0 || largo > d.length - i - 12) {
                return Optional.empty();
            }
            if (PNG_SE_QUEDA.contains(tipo)) {
                salida.write(d, i, 12 + largo);
            }
            if ("IEND".equals(tipo)) {
                return Optional.of(salida.toByteArray());
            }
            i += 12 + largo;
        }
    }

    private static Optional<byte[]> webp(byte[] d) {
        var salida = new ByteArrayOutputStream(d.length);
        salida.write(d, 0, 12);
        int declarado =
                8 + ByteBuffer.wrap(d, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (declarado < 20 || declarado > d.length) {
            return Optional.empty();
        }
        int i = 12;
        while (i < declarado) {
            String tipo = new String(d, i, 4, StandardCharsets.US_ASCII);
            int largo =
                    ByteBuffer.wrap(d, i + 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
            if (largo < 0 || largo > declarado - i - 8) {
                return Optional.empty();
            }
            int conRelleno = Math.min(8 + largo + (largo & 1), declarado - i);
            if (WEBP_SE_QUEDA.contains(tipo)) {
                byte[] trozo = java.util.Arrays.copyOfRange(d, i, i + conRelleno);
                if ("VP8X".equals(tipo)) {
                    trozo[8] = (byte) (trozo[8] & ~0x0C); // sin EXIF (0x08) ni XMP (0x04)
                }
                salida.writeBytes(trozo);
            }
            i += conRelleno;
        }
        byte[] r = salida.toByteArray();
        ByteBuffer.wrap(r, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(r.length - 8);
        return Optional.of(r);
    }

    private static int u16(byte[] d, int i) {
        return ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
    }

    private static boolean empiezaEn(byte[] d, int desde, byte[] firma) {
        if (desde + firma.length > d.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if (d[desde + i] != firma[i]) {
                return false;
            }
        }
        return true;
    }
}
