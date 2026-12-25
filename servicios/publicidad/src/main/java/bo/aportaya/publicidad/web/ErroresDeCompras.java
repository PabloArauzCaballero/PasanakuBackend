package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Los dos desenlaces de CU-139 que no son una regla de negocio (422): la compra que no se ve (404, sin contar si existe:
 * BOLA) y la billetera que no respondio (503: reintentar con la misma clave retoma, nada se cobra dos veces). Va antes
 * que el manejador global, que traduciria las dos como 422/500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErroresDeCompras {

    @ExceptionHandler(CompraNoEncontrada.class)
    ResponseEntity<ErrorApi> noEncontrada(CompraNoEncontrada e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "Esa compra no existe.", Traza.actual()));
    }

    @ExceptionHandler(BilleteraNoDisponible.class)
    ResponseEntity<ErrorApi> billeteraNoDisponible(BilleteraNoDisponible e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
