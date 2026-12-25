package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.RecursoAjeno;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * D4 · Un recurso ajeno responde 404 con el codigo y el texto que ya tiene una ruta inexistente
 * ({@code AP-VAL-05}): ningun codigo nuevo y ninguna pista de que el recurso existe.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class RecursoAjenoHttp {

    @ExceptionHandler(RecursoAjeno.class)
    ResponseEntity<ErrorApi> recursoAjeno(RecursoAjeno e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", e.getMessage(), Traza.actual()));
    }
}
