package bo.aportaya.publicidad.socios.dominio;

import java.util.Optional;

/**
 * El tipo de un archivo por sus PRIMEROS BYTES, nunca por la extension ni por el {@code Content-Type} que manda el
 * cliente (ADR-034): los dos los elige quien sube. Reconoce lo que el lote necesita: PDF, JPEG, PNG, WebP, ZIP (que
 * tambien es la envoltura de un XLSX) y CSV (texto UTF-8 sin bytes de control). Lo demas: vacio.
 */
public final class TipoRealDeArchivo {

    public static final String PDF = "application/pdf";
    public static final String JPEG = "image/jpeg";
    public static final String PNG = "image/png";
    public static final String WEBP = "image/webp";
    public static final String ZIP = "application/zip";
    public static final String CSV = "text/csv";

    private TipoRealDeArchivo() {}

    public static Optional<String> de(byte[] datos) {
        if (datos == null || datos.length < 4) {
            return Optional.empty();
        }
        if (empiezaCon(datos, 0x25, 0x50, 0x44, 0x46, 0x2D)) {
            return Optional.of(PDF);
        }
        if (empiezaCon(datos, 0xFF, 0xD8, 0xFF)) {
            return Optional.of(JPEG);
        }
        if (empiezaCon(datos, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return Optional.of(PNG);
        }
        if (datos.length >= 12
                && empiezaCon(datos, 0x52, 0x49, 0x46, 0x46)
                && datos[8] == 'W'
                && datos[9] == 'E'
                && datos[10] == 'B'
                && datos[11] == 'P') {
            return Optional.of(WEBP);
        }
        if (empiezaCon(datos, 0x50, 0x4B, 0x03, 0x04)) {
            return Optional.of(ZIP);
        }
        return esTexto(datos) ? Optional.of(CSV) : Optional.empty();
    }

    /** Texto plano: ningun byte de control salvo tab, salto y retorno, y ningun NUL (un binario renombrado tiene). */
    private static boolean esTexto(byte[] datos) {
        int mirar = Math.min(datos.length, 4096);
        for (int i = 0; i < mirar; i++) {
            int b = datos[i] & 0xFF;
            if (b < 0x20 && b != '\t' && b != '\n' && b != '\r') {
                return false;
            }
            if (b == 0x7F) {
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
