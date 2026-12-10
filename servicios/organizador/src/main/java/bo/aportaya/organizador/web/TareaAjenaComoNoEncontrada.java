package bo.aportaya.organizador.web;

import bo.aportaya.organizador.aplicacion.AdministradorDelGrupo;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** AP-CU96-07 · el grupo de la tarea no es de quien llama, o la tarea no existe: la misma respuesta 404 (BOLA, D4). */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class TareaAjenaComoNoEncontrada {

    @ExceptionHandler(AdministradorDelGrupo.NoEsDelGrupo.class)
    ResponseEntity<ErrorApi> noEsDelGrupo(AdministradorDelGrupo.NoEsDelGrupo e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
