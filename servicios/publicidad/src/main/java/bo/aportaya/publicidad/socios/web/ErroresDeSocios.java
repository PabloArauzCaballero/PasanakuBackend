package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Los desenlaces de {@code /socios/**} que no son un 422 de regla: cada {@link ErrorDeSocio} sale con SU estado (404,
 * 403, 409, 413, 503) y su codigo del contrato. Va antes que el manejador global. La bitacora lleva el codigo, nunca el
 * detalle (puede nombrar un campo, nunca un valor de una persona).
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErroresDeSocios {

    private static final Logger BITACORA = LoggerFactory.getLogger(ErroresDeSocios.class);

    @ExceptionHandler(ErrorDeSocio.class)
    ResponseEntity<ErrorApi> deSocio(ErrorDeSocio e) {
        BITACORA.info("socios: {} {}", e.estado(), e.codigo());
        return ResponseEntity.status(e.estado())
                .body(new ErrorApi(e.codigo(), e.getMessage(), e.detalle(), Traza.actual()));
    }

    /** Un archivo mas grande que el tope de multipart (CU-143 2b, CU-144, CU-147): 413, nunca un 500. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorApi> demasiadoGrande(MaxUploadSizeExceededException e) {
        BITACORA.info("socios: 413 multipart");
        return ResponseEntity.status(413)
                .body(new ErrorApi(
                        "AP-VAL-02",
                        "El archivo supera el tamano maximo.",
                        Map.of("campo", "archivo"),
                        Traza.actual()));
    }

    /**
     * CU-146: un campo PROTEGIDO en el PATCH del perfil es 422 AP-CU146-01 con el campo, ANTES de la validacion generica
     * (el contrato no los declara a proposito); cualquier otro desconocido del perfil, 400 AP-VAL-01 con el campo. El
     * resto de los cuerpos ilegibles sale igual que en el manejador global (400 AP-VAL-02, sin el mensaje del parser).
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorApi> ilegible(HttpMessageNotReadableException e, HttpServletRequest pedido) {
        Throwable t = e;
        while (t != null && !(t instanceof UnrecognizedPropertyException)) {
            t = t.getCause() == t ? null : t.getCause();
        }
        if (t instanceof UnrecognizedPropertyException campo
                && pedido.getRequestURI().matches("^/socios/[^/]+/perfil$")) {
            String nombre = campo.getPropertyName();
            if (PerfilDelSocio.PROTEGIDOS.contains(nombre)) {
                BITACORA.info("socios: 422 AP-CU146-01");
                return ResponseEntity.unprocessableEntity()
                        .body(new ErrorApi(
                                "AP-CU146-01",
                                "Ese dato identifica legalmente al socio y solo cambia con un expediente nuevo.",
                                Map.of("campo", nombre),
                                Traza.actual()));
            }
            return ResponseEntity.badRequest()
                    .body(new ErrorApi(
                            "AP-VAL-01", "Ese campo no se puede editar.", Map.of("campo", nombre), Traza.actual()));
        }
        BITACORA.info("entrada mal formada: {}", e.getClass().getSimpleName());
        return ResponseEntity.badRequest()
                .body(ErrorApi.de("AP-VAL-02", "Revisa el formato de los datos enviados.", Traza.actual()));
    }
}
