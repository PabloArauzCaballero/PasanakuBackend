package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;

/**
 * Decide el tipo mirando los **primeros bytes**, no la extension ni el
 * {@code Content-Type} que mando el cliente (ADR-034, regla 2).
 *
 * <p>Las dos cosas las elige quien sube, y quien sube puede estar atacando: un
 * ejecutable renombrado a {@code .jpg} pasa cualquier comprobacion de extension.
 */
public final class TipoPorContenido {

    private TipoPorContenido() {}

    /** Cuantos bytes hay que espiar para decidir. */
    public static final int BYTES_A_MIRAR = 12;

    public static String detectar(byte[] inicio) {
        if (inicio == null || inicio.length < 4) {
            throw new ErrorDeDominio("El archivo es demasiado corto para ser una imagen");
        }
        if (empiezaCon(inicio, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (empiezaCon(inicio, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (empiezaCon(inicio, 0x25, 0x50, 0x44, 0x46)) {
            return "application/pdf";
        }
        // MKT Ola 3 (adjuntos del chat). WebP: «RIFF» + tamano + «WEBP» (los 12 bytes que se miran).
        if (empiezaCon(inicio, 0x52, 0x49, 0x46, 0x46) && tieneEn(inicio, 8, 0x57, 0x45, 0x42, 0x50)) {
            return "image/webp";
        }
        // M4A: caja «ftyp» en el byte 4 con la marca «M4A ». Un MP4 de video (otra marca) NO es audio.
        if (tieneEn(inicio, 4, 0x66, 0x74, 0x79, 0x70) && tieneEn(inicio, 8, 0x4D, 0x34, 0x41, 0x20)) {
            return "audio/mp4";
        }
        // Ogg (Opus): «OggS».
        if (empiezaCon(inicio, 0x4F, 0x67, 0x67, 0x53)) {
            return "audio/ogg";
        }
        // AAC en ADTS: sincronismo de 12 bits en 1, capa 00 (0xFFF1 MPEG-4 o 0xFFF9 MPEG-2, sin CRC o con el).
        if ((inicio[0] & 0xFF) == 0xFF && ((inicio[1] & 0xF6) == 0xF0)) {
            return "audio/aac";
        }
        throw new ErrorDeDominio("No reconocemos ese archivo. Sacá la foto de nuevo.");
    }

    private static boolean tieneEn(byte[] datos, int desde, int... firma) {
        if (datos.length < desde + firma.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if ((datos[desde + i] & 0xFF) != firma[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean empiezaCon(byte[] datos, int... firma) {
        if (datos.length < firma.length) {
            return false;
        }
        for (int i = 0; i < firma.length; i++) {
            if ((datos[i] & 0xFF) != firma[i]) {
                return false;
            }
        }
        return true;
    }
}
