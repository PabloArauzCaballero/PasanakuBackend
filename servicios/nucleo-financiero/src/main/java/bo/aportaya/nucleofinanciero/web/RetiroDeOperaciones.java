package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce {@link OperacionRetirada} a {@code 410} con el cuerpo de error del contrato. Va antes que el manejador
 * comun porque aquel no conoce el {@code 410} y lo dejaria salir como {@code 500}.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class RetiroDeOperaciones {

    @ExceptionHandler(OperacionRetirada.class)
    ResponseEntity<ErrorApi> retirada(OperacionRetirada e) {
        return ResponseEntity.status(HttpStatus.GONE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU11-16 · la orden de retiro no existe (o la politica de fila no la deja ver): 404 del contrato 1.6.0. */
    @ExceptionHandler(bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado.class)
    ResponseEntity<ErrorApi> retiroNoEncontrado(
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro.RetiroNoEncontrado e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU10-09 · la orden de recarga no existe o no es de quien pregunta: 404 del contrato 1.11.0. */
    @ExceptionHandler(bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga.RecargaNoEncontrada.class)
    ResponseEntity<ErrorApi> recargaNoEncontrada(
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga.RecargaNoEncontrada e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU24-09 · el asiento no existe: 404 del contrato 2.2.0. */
    @ExceptionHandler(bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoNoEncontrado.class)
    ResponseEntity<ErrorApi> asientoNoEncontrado(
            bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDeAsientos.AsientoNoEncontrado e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
