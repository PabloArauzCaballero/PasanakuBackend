package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.MonedaQueNoCoincide;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduce {@link MonedaQueNoCoincide} a {@code 400 AP-VAL-01} con el error en su campo: el mismo sobre que el
 * manejador comun usa para un campo que no cumple el contrato (codigo, mensaje y {@code detalle} campo → motivo).
 *
 * <p>Va antes que el manejador comun porque aquel trataria la excepcion como una regla del dominio
 * ({@code 422 AP-DOM-01}) y el cliente no sabria que campo corregir. Mismo patron que
 * {@code nucleofinanciero.web.RetiroDeOperaciones}.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ValidacionDeMoneda {

    @ExceptionHandler(MonedaQueNoCoincide.class)
    ResponseEntity<ErrorApi> monedaQueNoCoincide(MonedaQueNoCoincide e) {
        return ResponseEntity.badRequest()
                .body(new ErrorApi(
                        "AP-VAL-01",
                        "Revisa los datos del formulario.",
                        Map.of(e.campo(), e.getMessage()),
                        Traza.actual()));
    }
}
