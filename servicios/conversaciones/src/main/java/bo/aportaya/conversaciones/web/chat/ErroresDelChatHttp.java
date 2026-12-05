package bo.aportaya.conversaciones.web.chat;

import bo.aportaya.conversaciones.dominio.chat.Cursor;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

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

    @ExceptionHandler(Cursor.Ilegible.class)
    ResponseEntity<ErrorApi> cursorIlegible(Cursor.Ilegible e) {
        return ResponseEntity.badRequest()
                .body(ErrorApi.de("AP-VAL-02", "El cursor de la pagina no es valido.", Traza.actual()));
    }
}
