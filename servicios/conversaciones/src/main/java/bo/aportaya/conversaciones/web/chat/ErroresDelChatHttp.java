package bo.aportaya.conversaciones.web.chat;

import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Los desenlaces del chat que no son un 422 (contrato 0.1.0): 404 sin contar por que (BOLA), 409 de estado, 503 de
 * dependencia, 429 con {@code Retry-After} y 400 por cursor ilegible. Va antes que el manejador global, que los
 * traduciria como 422 o 500. Sin eco de lo que la persona escribio (regla 90.2.1).
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErroresDelChatHttp {

    @ExceptionHandler(ErroresDelChat.NoEncontrado.class)
    ResponseEntity<ErrorApi> noEncontrado(ErroresDelChat.NoEncontrado e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "No encontramos lo que buscas.", Traza.actual()));
    }

    @ExceptionHandler(ErroresDelChat.Conflicto.class)
    ResponseEntity<ErrorApi> conflicto(ErroresDelChat.Conflicto e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(ErroresDelChat.NoDisponible.class)
    ResponseEntity<ErrorApi> noDisponible(ErroresDelChat.NoDisponible e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(ErroresDelChat.LimiteDeEnvio.class)
    ResponseEntity<ErrorApi> limite(ErroresDelChat.LimiteDeEnvio e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(
                        "Retry-After",
                        String.valueOf(Math.max(1, (e.reintentarEn().toMillis() + 999) / 1000)))
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(ErroresDelChat.ConsultaInvalida.class)
    ResponseEntity<ErrorApi> consultaInvalida(ErroresDelChat.ConsultaInvalida e) {
        return ResponseEntity.badRequest().body(ErrorApi.de("AP-VAL-02", e.getMessage(), Traza.actual()));
    }

    /**
     * CU-152 · el adjunto supera {@code spring.servlet.multipart.max-file-size} (10 MB) o el pedido entero: el
     * contenedor lo corta antes del controlador y, sin esto, caia en el 500 del manejador global (R0 H-1). Es el mismo
     * desenlace que el caso de uso da a un archivo pesado: 422 AP-CU152-03.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorApi> archivoDemasiadoGrande(MaxUploadSizeExceededException e) {
        return ResponseEntity.unprocessableEntity()
                .body(ErrorApi.de("AP-CU152-03", "Ese archivo no se puede enviar: pesa demasiado.", Traza.actual()));
    }

    @ExceptionHandler(ErroresDelChat.EntradaInvalida.class)
    ResponseEntity<ErrorApi> entradaInvalida(ErroresDelChat.EntradaInvalida e) {
        return ResponseEntity.badRequest()
                .body(new ErrorApi(
                        "AP-VAL-01",
                        "Revisa los datos del formulario.",
                        Map.of(e.campo(), e.getMessage()),
                        Traza.actual()));
    }

    @ExceptionHandler(Cursor.Ilegible.class)
    ResponseEntity<ErrorApi> cursorIlegible(Cursor.Ilegible e) {
        return ResponseEntity.badRequest()
                .body(ErrorApi.de("AP-VAL-02", "El cursor de la pagina no es valido.", Traza.actual()));
    }
}
