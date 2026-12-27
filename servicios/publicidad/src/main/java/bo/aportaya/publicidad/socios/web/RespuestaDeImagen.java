package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda.Imagen;
import java.time.Duration;
import java.util.Optional;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Los bytes de una imagen con las cabeceras que impiden usarla como otra cosa: el tipo es el REAL, el navegador no lo
 * adivina, y si alguien la abre sola no puede ejecutar nada (OWASP File Upload).
 */
public final class RespuestaDeImagen {

    private RespuestaDeImagen() {}

    /** La tienda, sin sesion: una hora en cache. Si moderacion la retira, deja de verse a lo sumo una hora despues. */
    public static ResponseEntity<Resource> publica(Optional<Imagen> imagen) {
        return responder(imagen, CacheControl.maxAge(Duration.ofHours(1)).cachePublic());
    }

    /** Con sesion: no se guarda en caches compartidas ni en disco. */
    public static ResponseEntity<Resource> privada(Optional<Imagen> imagen) {
        return responder(imagen, CacheControl.noStore());
    }

    private static ResponseEntity<Resource> responder(Optional<Imagen> imagen, CacheControl cache) {
        return imagen.map(i -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(i.tipo()))
                        .cacheControl(cache)
                        .header("X-Content-Type-Options", "nosniff")
                        .header("Content-Security-Policy", "default-src 'none'; sandbox")
                        .header("Content-Disposition", "inline")
                        .contentLength(i.abierto().bytes())
                        .body((Resource) new InputStreamResource(i.abierto().datos())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
