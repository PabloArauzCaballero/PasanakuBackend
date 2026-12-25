package bo.aportaya.plataforma.web.errores;

import bo.aportaya.plataforma.web.traza.Traza;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** El cliente pide la respuesta en un formato que la ruta no da, o lo escribe mal: es 406, no un fallo del servidor. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TipoDeRespuestaNoAdmitido {

    private static final Logger BITACORA = LoggerFactory.getLogger(TipoDeRespuestaNoAdmitido.class);

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    ResponseEntity<ErrorApi> tipoNoAdmitido(HttpMediaTypeNotAcceptableException e) {
        // Sin el valor de Accept: lo escribe el cliente y no va a la bitacora.
        BITACORA.info("tipo de respuesta no admitido");
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE)
                .body(ErrorApi.de("AP-VAL-04", "No podemos responder en el formato que se pide.", Traza.actual()));
    }
}
