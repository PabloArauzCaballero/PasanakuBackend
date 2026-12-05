package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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
}
