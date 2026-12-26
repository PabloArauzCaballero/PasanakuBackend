package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import bo.aportaya.publicidad.aplicacion.CU167EntregarConCodigo.CodigoNoDisponible;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio.AlmacenNoDisponible;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Los desenlaces de CU-139 y CU-167 que no son una regla de negocio (422): la compra que no se ve (404, sin contar si existe:
 * BOLA) y la billetera que no respondio (503: reintentar con la misma clave retoma, nada se cobra dos veces). Va antes
 * que el manejador global, que traduciria las dos como 422/500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ErroresDeCompras {

    private static final Logger BITACORA = LoggerFactory.getLogger(ErroresDeCompras.class);

    @ExceptionHandler(CompraNoEncontrada.class)
    ResponseEntity<ErrorApi> noEncontrada(CompraNoEncontrada e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "Esa compra no existe.", Traza.actual()));
    }

    /** AP-CU167-05: falta el secreto de los codigos; falla cerrado. */
    @ExceptionHandler(CodigoNoDisponible.class)
    ResponseEntity<ErrorApi> codigoNoDisponible(CodigoNoDisponible e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /**
     * AP-CU147-08: la foto existe y ahora no se puede traer. Es 404 y no 503 porque el gateway saca de servicio a quien
     * contesta 503 seguido, y sin fotos la tienda tiene que seguir andando. {@code no-store}: nadie guarda ese 404. Guardar
     * una foto si contesta 503 (AP-CU147-09). El tipo va fijo porque un visor de imagenes no acepta JSON.
     */
    @ExceptionHandler(AlmacenNoDisponible.class)
    ResponseEntity<ErrorApi> fotoNoDisponible(AlmacenNoDisponible e) {
        BITACORA.warn("foto no disponible: {}", e.getMessage()); // si falta o si el almacen no responde; nunca cual
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorApi.de("AP-CU147-08", "La foto no esta disponible en este momento.", Traza.actual()));
    }

    /**
     * El archivo existe y quien lo pide no acepta su formato: 406, con el cuerpo en JSON fijo para no negociarlo otra vez. Es un
     * error del pedido: como 500, el gateway lo contaria como una caida del servicio.
     */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    ResponseEntity<ErrorApi> formatoNoAceptado(HttpMediaTypeNotAcceptableException e) {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE)
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorApi.de("AP-VAL-04", "Este archivo no esta en el formato que se pide.", Traza.actual()));
    }

    @ExceptionHandler(BilleteraNoDisponible.class)
    ResponseEntity<ErrorApi> billeteraNoDisponible(BilleteraNoDisponible e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
