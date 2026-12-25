package bo.aportaya.publicidad.enlaces.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Quien escaneo un QR es una persona con un telefono: recibe una pagina que se entiende, no el JSON de error de la API.
 * El HTML es un archivo fijo, sin nada de la peticion adentro, y la CSP no deja cargar ni ejecutar nada.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class PaginaDeEnlaceNoDisponible {

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final String pagina = leer();

    @ExceptionHandler(EnlaceNoDisponible.class)
    ResponseEntity<String> noDisponible(EnlaceNoDisponible e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(HTML)
                .cacheControl(CacheControl.noStore())
                .header(
                        "Content-Security-Policy",
                        "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'")
                .header("Referrer-Policy", "no-referrer")
                .header("X-Robots-Tag", "noindex")
                .body(pagina);
    }

    private static String leer() {
        try (InputStream archivo =
                PaginaDeEnlaceNoDisponible.class.getResourceAsStream("/enlaces/no-disponible.html")) {
            return new String(archivo.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException falta) {
            throw new UncheckedIOException(falta);
        }
    }
}
