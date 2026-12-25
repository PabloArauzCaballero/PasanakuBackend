package bo.aportaya.publicidad.socios.dominio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Si una imagen es de verdad y se puede abrir sin agotar la memoria de quien la mira (OWASP File Upload: bomba de
 * descompresion). Un archivo de pocos KB puede declarar miles de millones de pixeles: las medidas se leen de la cabecera
 * ANTES de decodificar, y recien entonces se decodifica, salteando pixeles para no reservarla entera.
 *
 * <p>JPEG y PNG se decodifican. WebP no tiene decodificador en Java: se exigen sus medidas en
 * cada trozo de imagen, y no se admite animado.
 */
public final class MedidasDeImagen {

    /** 25 millones de pixeles: el doble de la foto de un telefono comun; la app las manda mucho mas chicas. */
    private static final long PIXELES_ADMITIDOS = 25_000_000L;

    private static final int LADO_ADMITIDO = 8_000;
    private static final int LADO_DE_LA_PRUEBA = 256;

    private MedidasDeImagen() {}

    public static boolean admite(byte[] datos, String tipo) {
        try {
            return TipoRealDeArchivo.WEBP.equals(tipo) ? webp(datos) : decodifica(datos, tipo);
        } catch (IOException | RuntimeException ilegible) {
            return false; // el decodificador avisa de mil formas que los bytes no son una imagen
        }
    }

    private static boolean cabe(long ancho, long alto) {
        return ancho > 0
                && alto > 0
                && ancho <= LADO_ADMITIDO
                && alto <= LADO_ADMITIDO
                && ancho * alto <= PIXELES_ADMITIDOS;
    }

    private static boolean decodifica(byte[] datos, String tipo) throws IOException {
        ImageReader lector = ImageIO.getImageReadersByMIMEType(tipo).next();
        try (var flujo = new MemoryCacheImageInputStream(new ByteArrayInputStream(datos))) {
            lector.setInput(flujo, true, true);
            int ancho = lector.getWidth(0);
            int alto = lector.getHeight(0);
            if (!cabe(ancho, alto)) {
                return false;
            }
            int salto = Math.max(1, Math.max(ancho, alto) / LADO_DE_LA_PRUEBA);
            var p = lector.getDefaultReadParam();
            p.setSourceSubsampling(salto, salto, 0, 0);
            // Un JPEG CMYK es valido y no se puede armar como imagen: alcanza con leer sus muestras.
            return (lector.canReadRaster() ? lector.readRaster(0, p) : lector.read(0, p)) != null;
        } finally {
            lector.dispose();
        }
    }

    private static boolean webp(byte[] d) {
        ByteBuffer b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        boolean hayImagen = false;
        int i = 12;
        while (i + 8 <= d.length) {
            String trozo = new String(d, i, 4, StandardCharsets.US_ASCII);
            int largo = b.getInt(i + 4);
            int en = i + 8;
            // Sin animados: sus cuadros traen trozos adentro y una foto de producto no los necesita. Y todo largo tiene
            // que
            // entrar en lo que queda: uno negativo hacia retroceder el recorrido y el hilo no terminaba nunca.
            if (trozo.startsWith("ANM") || largo < 0 || largo > d.length - en || !medidas(b, trozo, en)) {
                return false;
            }
            hayImagen |= trozo.startsWith("VP8") && !"VP8X".equals(trozo);
            i = Math.addExact(en, largo + (largo & 1));
        }
        return hayImagen;
    }

    private static boolean medidas(ByteBuffer b, String trozo, int en) {
        return switch (trozo) {
            case "VP8X" -> cabe(1L + tresBytes(b, en + 4), 1L + tresBytes(b, en + 7));
            case "VP8 " -> tresBytes(b, en + 3) == 0x2A019D && cabe(catorceBits(b, en + 6), catorceBits(b, en + 8));
            case "VP8L" -> {
                int medidas = b.getInt(en + 1);
                yield b.get(en) == 0x2F && cabe(1L + (medidas & 0x3FFF), 1L + ((medidas >> 14) & 0x3FFF));
            }
            default -> true;
        };
    }

    private static int tresBytes(ByteBuffer b, int en) {
        return (b.get(en) & 0xFF) | (b.get(en + 1) & 0xFF) << 8 | (b.get(en + 2) & 0xFF) << 16;
    }

    private static int catorceBits(ByteBuffer b, int en) {
        return b.getShort(en) & 0x3FFF;
    }
}
