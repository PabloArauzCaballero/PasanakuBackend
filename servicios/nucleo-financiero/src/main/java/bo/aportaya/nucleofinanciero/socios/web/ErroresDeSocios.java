package bo.aportaya.nucleofinanciero.socios.web;

import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce {@link ErrorDeSocio} al estado de su contrato. Va antes que el manejador comun, que lo dejaria en 422.
 * Sin detalle: el 404 y el 403 no cuentan nada del socio ni de su saldo.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErroresDeSocios {

    private static final Logger BITACORA = LoggerFactory.getLogger(ErroresDeSocios.class);

    @ExceptionHandler(ErrorDeSocio.class)
    ResponseEntity<ErrorApi> deSocio(ErrorDeSocio e) {
        BITACORA.info("billetera del socio: {} {}", e.estado().value(), e.codigo());
        return ResponseEntity.status(e.estado()).body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
