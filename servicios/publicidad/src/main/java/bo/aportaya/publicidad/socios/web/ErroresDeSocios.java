package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Los desenlaces de {@code /socios/**} que no son un 422 de regla: cada {@link ErrorDeSocio} sale con SU estado (404,
 * 403, 409, 413, 503) y su codigo del contrato. Va antes que el manejador global. La bitacora lleva el codigo, nunca el
 * detalle (puede nombrar un campo, nunca un valor de una persona).
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErroresDeSocios {

    private static final Logger BITACORA = LoggerFactory.getLogger(ErroresDeSocios.class);

    @ExceptionHandler(ErrorDeSocio.class)
    ResponseEntity<ErrorApi> deSocio(ErrorDeSocio e) {
        BITACORA.info("socios: {} {}", e.estado(), e.codigo());
        return ResponseEntity.status(e.estado())
                .body(new ErrorApi(e.codigo(), e.getMessage(), e.detalle(), Traza.actual()));
    }

    /** Un archivo mas grande que el tope de multipart (CU-143 2b, CU-144, CU-147): 413, nunca un 500. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorApi> demasiadoGrande(MaxUploadSizeExceededException e) {
        BITACORA.info("socios: 413 multipart");
        return ResponseEntity.status(413)
                .body(new ErrorApi(
                        "AP-VAL-02",
                        "El archivo supera el tamano maximo.",
                        Map.of("campo", "archivo"),
                        Traza.actual()));
    }
}
