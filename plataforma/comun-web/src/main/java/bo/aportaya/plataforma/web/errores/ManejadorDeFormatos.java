package bo.aportaya.plataforma.web.errores;

import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * Los errores de quien llama al subir o pedir un archivo, que salian como 500: subir sin el archivo es 400, un archivo
 * que supera el tope es 413 y pedir la respuesta en un formato que la ruta no da es 406.
 *
 * <p>Va antes que {@link ManejadorGlobalDeErrores} —que atrapa todo {@code Exception}— y despues de los de cada
 * servicio, que pueden dar su propio codigo (chat, socios).
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 100)
public class ManejadorDeFormatos {

    @ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
    public ResponseEntity<ErrorApi> archivoAusente(Exception e) {
        return responder(HttpStatus.BAD_REQUEST, "AP-VAL-02", "Falta el archivo o llego incompleto.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorApi> archivoDemasiadoGrande(MaxUploadSizeExceededException e) {
        return responder(HttpStatus.PAYLOAD_TOO_LARGE, "AP-VAL-02", "El archivo supera el tamano maximo.");
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ErrorApi> formatoNoDisponible(HttpMediaTypeNotAcceptableException e) {
        return responder(HttpStatus.NOT_ACCEPTABLE, "AP-VAL-06", "Esa ruta no responde en el formato pedido.");
    }

    /** El tipo va escrito: quien pidio un PDF tambien tiene que poder leer el error. */
    private ResponseEntity<ErrorApi> responder(HttpStatus estado, String codigo, String mensaje) {
        return ResponseEntity.status(estado)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorApi.de(codigo, mensaje, Traza.actual()));
    }
}
