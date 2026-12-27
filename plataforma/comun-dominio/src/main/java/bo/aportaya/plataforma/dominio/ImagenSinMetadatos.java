package bo.aportaya.plataforma.dominio;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/**
 * Quita los metadatos de una foto antes de guardarla: una foto de telefono lleva la ubicacion GPS, el modelo y la fecha,
 * y la ve otra persona. Copia solo lo necesario para verla (lista de lo que SE QUEDA, no de lo que se saca) y corta lo
 * que venga despues del fin de la imagen. Conserva la orientacion, sola, porque sin ella la foto se ve girada. No
 * recomprime. Vacio si la estructura no cierra o si adentro no hay ninguna imagen: un archivo asi no es una foto.
 */
public final class ImagenSinMetadatos {

    private static final Set<String> PNG_SE_QUEDA = Set.of(
            "IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB", "iCCP", "sBIT", "bKGD", "pHYs", "acTL",
            "fcTL", "fdAT");
    private static final Set<String> WEBP_SE_QUEDA = Set.of("VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF", "ICCP");
    private static final Set<String> WEBP_IMAGEN = Set.of("VP8 ", "VP8L", "ANMF");
    private static final byte[] ICC = "ICC_PROFILE\0".getBytes(StandardCharsets.US_ASCII);
    private static final int BANDERA_EXIF = 0x08;

    private ImagenSinMetadatos() {}

    public static Optional<byte[]> de(byte[] datos, String tipo) {
        try {
            return switch (tipo) {
                case "image/jpeg" -> jpeg(datos);
                case "image/png" -> png(datos);
                case "image/webp" -> webp(datos);
                default -> Optional.empty();
            };
        } catch (IndexOutOfBoundsException | java.nio.BufferUnderflowException | IllegalArgumentException truncado) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ JPEG

    private static Optional<byte[]> jpeg(byte[] d) {
        var cuerpo = new ByteArrayOutputStream(d.length);
        int orientacion = 0;
        boolean cuadro = false;
        boolean barrido = false;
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
            if (marca == 0xE1 && orientacion == 0) {
                orientacion = OrientacionExif.deSegmento(d, i + 4, i + largo);
            }
            cuadro |= esCuadro(marca);
            if (seQueda(d, i, marca)) {
                cuerpo.write(d, i, largo);
            }
            i += largo;
            if (marca == 0xDA) {
                int fin = finDelBarrido(d, i);
                cuerpo.write(d, i, fin - i);
                barrido |= fin > i;
                i = fin;
            }
        }
        if (!cuadro || !barrido) {
            return Optional.empty();
        }
        var salida = new ByteArrayOutputStream(d.length);
        salida.write(0xFF);
        salida.write(0xD8);
        if (orientacion > 1) {
            salida.writeBytes(OrientacionExif.segmento(orientacion));
        }
        salida.writeBytes(cuerpo.toByteArray());
        salida.write(0xFF);
        salida.write(0xD9);
        return Optional.of(salida.toByteArray());
    }

    /** Las medidas de la imagen (SOF0..SOF15); C4, C8 y CC son otra cosa. */
    private static boolean esCuadro(int marca) {
        return marca >= 0xC0 && marca <= 0xCF && marca != 0xC4 && marca != 0xC8 && marca != 0xCC;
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

    // ------------------------------------------------------------------ PNG y WebP

    /** La orientacion va entre la cabecera y lo demas: el formato no la admite en el medio de la imagen. */
    private static Optional<byte[]> png(byte[] d) {
        var cabecera = new ByteArrayOutputStream();
        var resto = new ByteArrayOutputStream(d.length);
        int orientacion = 0;
        boolean imagen = false;
        int i = 8;
        while (true) {
            int largo = ByteBuffer.wrap(d, i, 4).getInt();
            String tipo = new String(d, i + 4, 4, StandardCharsets.US_ASCII);
            if (largo < 0 || largo > d.length - i - 12) {
                return Optional.empty();
            }
            if (PNG_SE_QUEDA.contains(tipo)) {
                ("IHDR".equals(tipo) ? cabecera : resto).write(d, i, 12 + largo);
            } else if ("eXIf".equals(tipo) && orientacion == 0) {
                orientacion = OrientacionExif.deTrozo(d, i + 8, i + 8 + largo);
            }
            imagen |= "IDAT".equals(tipo) && largo > 0;
            if ("IEND".equals(tipo)) {
                break;
            }
            i += 12 + largo;
        }
        if (cabecera.size() == 0 || !imagen) {
            return Optional.empty();
        }
        var salida = new ByteArrayOutputStream(d.length);
        salida.write(d, 0, 8);
        salida.writeBytes(cabecera.toByteArray());
        if (orientacion > 1) {
            salida.writeBytes(OrientacionExif.trozoPng(orientacion));
        }
        salida.writeBytes(resto.toByteArray());
        return Optional.of(salida.toByteArray());
    }

    /** Solo el WebP extendido (VP8X) puede llevar EXIF: en los otros ningun visor lo mira, asi que no hay que conservar. */
    private static Optional<byte[]> webp(byte[] d) {
        var salida = new ByteArrayOutputStream(d.length);
        salida.write(d, 0, 12);
        int declarado =
                8 + ByteBuffer.wrap(d, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (declarado < 20 || declarado > d.length) {
            return Optional.empty();
        }
        int orientacion = 0;
        int banderas = -1;
        boolean imagen = false;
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
                    banderas = salida.size() + 8;
                }
                salida.writeBytes(trozo);
            } else if ("EXIF".equals(tipo) && orientacion == 0) {
                orientacion = OrientacionExif.deTrozo(d, i + 8, i + 8 + largo);
            }
            imagen |= WEBP_IMAGEN.contains(tipo) && largo > 0;
            i += conRelleno;
        }
        if (!imagen) {
            return Optional.empty();
        }
        boolean girada = orientacion > 1 && banderas > 0;
        if (girada) {
            if ((salida.size() & 1) == 1) {
                salida.write(0); // el relleno que le faltaba al ultimo trozo
            }
            salida.writeBytes(OrientacionExif.trozoWebp(orientacion));
        }
        byte[] r = salida.toByteArray();
        if (girada) {
            r[banderas] |= BANDERA_EXIF;
        }
        ByteBuffer.wrap(r, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(r.length - 8);
        return Optional.of(r);
    }

    private static int u16(byte[] d, int i) {
        return ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
    }

    static boolean empiezaEn(byte[] d, int desde, byte[] firma) {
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
