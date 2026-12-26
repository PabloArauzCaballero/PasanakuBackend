package bo.aportaya.publicidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ImagenSinMetadatos;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * Que imagen se admite para un anuncio. El tipo y las medidas salen del CONTENIDO (ADR-034): la extension y el
 * {@code Content-Type} los elige quien sube. Las medidas se leen del encabezado, sin descomprimir la imagen entera.
 */
public record ImagenDeAnuncio(String tipoMime, int ancho, int alto) {

    /** Donde quedan guardadas. Una pieza vieja, con una URL escrita a mano, no empieza asi y la app no la muestra. */
    public static final String CARPETA = "publicidad/anuncios";

    public static final int PESO_MAXIMO = 2 * 1024 * 1024;
    private static final int LADO_MINIMO = 600;
    private static final int LADO_MAXIMO = 4096;

    public static boolean esPropia(String recurso) {
        return recurso != null && recurso.startsWith(CARPETA + "/");
    }

    /** Se puede preguntar antes de leer la imagen. */
    public static void exigirPeso(long bytes) {
        if (bytes == 0) {
            throw noAdmitida("El archivo esta vacio.");
        }
        if (bytes > PESO_MAXIMO) {
            throw noAdmitida("La imagen pesa mas de 2 MB. Guardala mas liviana y volve a subirla.");
        }
    }

    public static ImagenDeAnuncio de(byte[] datos) {
        exigirPeso(datos == null ? 0 : datos.length);
        // Un `null` del lector y un archivo cortado son lo mismo para quien sube: no es una imagen que se pueda usar.
        try (var flujo = ImageIO.createImageInputStream(new ByteArrayInputStream(datos))) {
            var lectores = ImageIO.getImageReaders(flujo);
            if (lectores.hasNext()) {
                var lector = lectores.next();
                try {
                    lector.setInput(flujo, true, true);
                    return conMedidas(tipo(lector.getFormatName()), lector.getWidth(0), lector.getHeight(0));
                } finally {
                    lector.dispose();
                }
            }
        } catch (IOException | IndexOutOfBoundsException | IllegalArgumentException danada) {
            throw noAdmitida("No pudimos abrir la imagen: parece danada.");
        }
        throw noAdmitida("Ese archivo no es una imagen JPG o PNG.");
    }

    /** La imagen como se guarda: sin ubicacion ni datos del telefono. La ve cualquier persona que use la app. */
    public byte[] sinRastro(byte[] datos) {
        return ImagenSinMetadatos.de(datos, tipoMime)
                .orElseThrow(() -> noAdmitida("No pudimos abrir la imagen: parece danada."));
    }

    private static String tipo(String formato) {
        return switch (formato.toUpperCase(java.util.Locale.ROOT)) {
            case "JPEG", "JPG" -> "image/jpeg";
            case "PNG" -> "image/png";
            default -> throw noAdmitida("Ese archivo no es una imagen JPG o PNG.");
        };
    }

    private static ImagenDeAnuncio conMedidas(String tipo, int ancho, int alto) {
        int mayor = Math.max(ancho, alto);
        if (mayor < LADO_MINIMO) {
            throw noAdmitida("La imagen es muy chica: se veria borrosa. Necesita al menos 600 pixeles de lado.");
        }
        if (mayor > LADO_MAXIMO) {
            throw noAdmitida("La imagen es demasiado grande: hasta 4096 pixeles de lado.");
        }
        return new ImagenDeAnuncio(tipo, ancho, alto);
    }

    private static ErrorDeNegocio noAdmitida(String motivo) {
        return new ErrorDeNegocio(CodigoError.de(183, 1), motivo);
    }
}
