package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.ObligacionInexistente;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** AP-CU21-20 · la obligacion no existe: 404 con su codigo, no el 422 generico. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ObligacionAusenteComoNoEncontrada {

    @ExceptionHandler(ObligacionInexistente.class)
    ResponseEntity<ErrorApi> noExiste(ObligacionInexistente e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
