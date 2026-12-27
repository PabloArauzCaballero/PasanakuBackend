package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.EscribirArchivo.Formato;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/** Un archivo como descarga: adjunto, con su tipo y sin cache. */
final class RespuestaDeArchivo {

    private RespuestaDeArchivo() {}

    static ResponseEntity<Resource> de(byte[] archivo, Formato formato, String nombre) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, formato.tipo())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(nombre + "." + formato.extension())
                                .build()
                                .toString())
                .cacheControl(CacheControl.noStore())
                .body(new ByteArrayResource(archivo));
    }
}
