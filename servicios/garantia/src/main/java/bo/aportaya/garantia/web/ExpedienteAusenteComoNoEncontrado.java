package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ConsultarExpediente.ExpedienteNoEncontrado;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** AP-CU25-02 · el expediente no existe (o la RLS no lo deja ver): 404 del contrato 1.6.0, no el 422 generico. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ExpedienteAusenteComoNoEncontrado {

    @ExceptionHandler(ExpedienteNoEncontrado.class)
    ResponseEntity<ErrorApi> noEncontrado(ExpedienteNoEncontrado e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
