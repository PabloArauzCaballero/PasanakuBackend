package bo.aportaya.nucleofinanciero.socios.web;

import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Map;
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
public class ErroresDeSocios {

    private static final Logger BITACORA = LoggerFactory.getLogger(ErroresDeSocios.class);

    @ExceptionHandler(ErrorDeSocio.class)
    ResponseEntity<ErrorApi> deSocio(ErrorDeSocio e) {
        BITACORA.info("billetera del socio: {} {}", e.estado().value(), e.codigo());
        return ResponseEntity.status(e.estado()).body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /**
     * H4 de R0 #636: {@code "0.00"} cumple el patron de {@code Importe} pero no es un retiro. Sale como cualquier campo
     * invalido del contrato (400 AP-VAL-01 con {@code monto.monto}, la forma del manejador comun) y no llega al caso
     * de uso.
     */
    @ExceptionHandler(MontoNoPositivo.class)
    ResponseEntity<ErrorApi> montoNoPositivo(MontoNoPositivo e) {
        return ResponseEntity.badRequest()
                .body(new ErrorApi(
                        "AP-VAL-01",
                        "Revisa los datos del formulario.",
                        Map.of("monto.monto", "un retiro tiene que ser mayor que 0.00"),
                        Traza.actual()));
    }

    /** El monto de un retiro del socio es 0.00 (o menos): rechazo de entrada, no de negocio. */
    public static class MontoNoPositivo extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public MontoNoPositivo() {
            super("monto: un retiro tiene que ser mayor que 0.00");
        }
    }
}
