package bo.aportaya.plataforma.archivos;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.List;

/**
 * Que se acepta subir, y hasta que tamaño. **Lista blanca, no lista negra** (ADR-034,
 * regla 1): lo que no esta declarado no entra.
 *
 * <p>El tipo se decide por el contenido —los primeros bytes— y no por la extension ni
 * por el {@code Content-Type} que mando el cliente: las dos cosas las elige quien
 * sube, y quien sube puede estar atacando.
 */
public enum AmbitoArchivo {
    /** Cedula, selfie de prueba de vida. Evidencia legal con diez años de retencion. */
    IDENTIDAD(8 * 1024 * 1024, List.of("image/jpeg", "image/png", "application/pdf")),
    /** Comprobante de pago que carga quien aporta. */
    COMPROBANTE(5 * 1024 * 1024, List.of("image/jpeg", "image/png", "application/pdf")),
    /** La factura de un proveedor de la empresa (erp, CU-212): el papel que respalda la compra. */
    FACTURA(8 * 1024 * 1024, List.of("image/jpeg", "image/png", "application/pdf")),
    /** Foto de perfil de la cuenta ({@code usuario.url_avatar}). Solo imagen: un PDF no es una cara. */
    PERFIL(5 * 1024 * 1024, List.of("image/jpeg", "image/png")),
    /** Reportes exportados y presentados al regulador. */
    REPORTE(50 * 1024 * 1024, List.of("application/pdf", "text/csv")),
    /**
     * Adjuntos del chat del marketplace (MKT Ola 3, CU-152, C9): fotos JPEG/PNG/WebP hasta 10 MB y audios M4A/AAC u
     * Ogg-Opus hasta 5 MB ({@link #tamanoMaximoPara}). Es el techo de la plataforma; el servicio puede exigir menos por
     * configuracion.
     */
    CHAT(
            10 * 1024 * 1024,
            List.of("image/jpeg", "image/png", "image/webp", "audio/mp4", "audio/aac", "audio/ogg"),
            5 * 1024 * 1024);

    private final long tamanoMaximo;
    private final List<String> tiposAdmitidos;
    private final long tamanoMaximoDeAudio;

    AmbitoArchivo(long tamanoMaximo, List<String> tiposAdmitidos) {
        this(tamanoMaximo, tiposAdmitidos, tamanoMaximo);
    }

    AmbitoArchivo(long tamanoMaximo, List<String> tiposAdmitidos, long tamanoMaximoDeAudio) {
        this.tamanoMaximo = tamanoMaximo;
        this.tiposAdmitidos = tiposAdmitidos;
        this.tamanoMaximoDeAudio = tamanoMaximoDeAudio;
    }

    /** El tope para un tipo ya detectado: los audios pueden tener uno menor que el del ambito (CHAT: 5 MB). */
    public long tamanoMaximoPara(String tipoDetectado) {
        return tipoDetectado != null && tipoDetectado.startsWith("audio/") ? tamanoMaximoDeAudio : tamanoMaximo;
    }

    /** {@link #exigirQueQuepa(long)} con el tope del tipo detectado. */
    public void exigirQueQuepa(long bytes, String tipoDetectado) {
        exigirQueQuepa(bytes);
        long tope = tamanoMaximoPara(tipoDetectado);
        if (bytes > tope) {
            throw new ErrorDeDominio(
                    "El archivo pesa mas de lo que admite este tramite (%d MB)".formatted(tope / (1024 * 1024)));
        }
    }

    /**
     * Los que ve otra persona: se guardan (condicion 111) y salen (285) sin la ubicacion ni los datos del telefono. La cedula y
     * los comprobantes no se tocan: son evidencia.
     */
    public boolean quitaElRastro() {
        return this == CHAT || this == PERFIL;
    }

    public long tamanoMaximo() {
        return tamanoMaximo;
    }

    public List<String> tiposAdmitidos() {
        return tiposAdmitidos;
    }

    /**
     * El primer tramo de la ruta logica. Debajo va la carpeta del
     * {@link DestinoDeObjeto}: el ambito dice de que tramite es el archivo, y la
     * carpeta, de que expediente.
     */
    public String prefijo() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public void exigirQueQuepa(long bytes) {
        if (bytes <= 0) {
            throw new ErrorDeDominio("Un archivo vacio no es un archivo");
        }
        if (bytes > tamanoMaximo) {
            throw new ErrorDeDominio("El archivo pesa mas de lo que admite este tramite (%d MB)"
                    .formatted(tamanoMaximo / (1024 * 1024)));
        }
    }

    public void exigirTipoAdmitido(String tipoDetectado) {
        if (!tiposAdmitidos.contains(tipoDetectado)) {
            throw new ErrorDeDominio("Ese tipo de archivo no se admite aca: " + tipoDetectado);
        }
    }
}
