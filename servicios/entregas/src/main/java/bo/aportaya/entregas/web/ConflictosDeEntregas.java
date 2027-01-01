package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.OrdenVivaExistente;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.traza.Traza;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * B2/B4 (EJEC10) · La segunda orden viva de una entrega es un CONFLICTO del contrato: {@code 409} con
 * {@code AP-CU28-09} y el esquema {@code Error}, no el {@code 409 R-DES-01} que armaba el manejador comun desde el
 * nombre del indice (fuera del patron {@code AP-CU} y con el texto mal codificado). Va antes que el manejador comun,
 * igual que {@code RetiroDeOperaciones} de nucleo-financiero, porque aquel trataria la excepcion como un 422.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ConflictosDeEntregas {

    /** AP-CU22-16: una entrega que no existe es 404, no un 422 (contrato 2.3.0). */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.ConsultarEntregas.EntregaNoEncontrada.class)
    ResponseEntity<ErrorApi> noEncontrada(bo.aportaya.entregas.aplicacion.ConsultarEntregas.EntregaNoEncontrada e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU22-27 · AP-CU22-28 · AP-CU22-29: retomar una entrega fallida (6.2.0). */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.NoFallida.class)
    ResponseEntity<ErrorApi> noFallida(bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.NoFallida e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.EnConflicto.class)
    ResponseEntity<ErrorApi> retomaEnConflicto(bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.EnConflicto e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.MismaPersona.class)
    ResponseEntity<ErrorApi> mismaPersona(bo.aportaya.entregas.aplicacion.RetomarEntregaFallida.MismaPersona e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU22-19 · B-34: quien consulta su cobro no integra el grupo. */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.ConsultarMiCobro.NoEsIntegrante.class)
    ResponseEntity<ErrorApi> noEsIntegrante(bo.aportaya.entregas.aplicacion.ConsultarMiCobro.NoEsIntegrante e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU22-18 · B-34: grupos no confirmo la pertenencia; falla cerrado con 503 (reintentable). */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.ConsultarMiCobro.PertenenciaNoConfirmada.class)
    ResponseEntity<ErrorApi> sinPertenencia(
            bo.aportaya.entregas.aplicacion.ConsultarMiCobro.PertenenciaNoConfirmada e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU22-20 · R10-06: no se puede registrar a quien afecta la lectura; no se muestra (503, reintentable). */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.ConsultarEntregas.TitularNoConfirmado.class)
    ResponseEntity<ErrorApi> sinTitular(bo.aportaya.entregas.aplicacion.ConsultarEntregas.TitularNoConfirmado e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU22-22 / AP-CU28-14 · H9: la sesion no es de operador; 403 antes de tocar la base. */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.ActoDeOperador.SoloOperador.class)
    ResponseEntity<ErrorApi> soloOperador(bo.aportaya.entregas.aplicacion.ActoDeOperador.SoloOperador e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU28-05 · R10-18: la orden que se quiere anular no existe (o la politica de fila no la muestra). */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.CU28AnularOrden.OrdenNoEncontrada.class)
    ResponseEntity<ErrorApi> ordenNoEncontrada(bo.aportaya.entregas.aplicacion.CU28AnularOrden.OrdenNoEncontrada e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU28-15 / AP-CU28-16 · R10-18: la orden no esta RETENIDA, o el proveedor informo que se pago. */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.CU28AnularOrden.NoAnulable.class)
    ResponseEntity<ErrorApi> noAnulable(bo.aportaya.entregas.aplicacion.CU28AnularOrden.NoAnulable e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU28-22 · R10-43: hay un pago informado sin conciliar en una orden anterior de la entrega. */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.PagoSinConciliar.class)
    ResponseEntity<ErrorApi> pagoSinConciliar(bo.aportaya.entregas.aplicacion.PagoSinConciliar e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU18-04 · P-25: la cuenta que se quiere decidir no existe (o la politica de fila no la muestra). */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.CuentaNoEncontrada.class)
    ResponseEntity<ErrorApi> cuentaNoEncontrada(
            bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.CuentaNoEncontrada e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU18-15 · P-25b: quien rechazo la cuenta no revisa su propia decision. */
    @ExceptionHandler(bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.MismoOperadorQueRechazo.class)
    ResponseEntity<ErrorApi> mismoOperador(
            bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.MismoOperadorQueRechazo e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /**
     * AP-CU18-12 / AP-CU18-14 / AP-CU18-16 · P-25: la cuenta ya fue decidida, la clave se uso en otra cuenta, o en otro
     * pedido (R10-30). AP-CU18-20: la cuenta no es la que se miro.
     */
    @ExceptionHandler({
        bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.YaDecidida.class,
        bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.ClaveDeOtraCuenta.class,
        bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.ClaveDeOtroPedido.class,
        bo.aportaya.entregas.aplicacion.RevisarCuentaPorDecidir.CuentaCambiada.class
    })
    ResponseEntity<ErrorApi> verificacionEnConflicto(bo.aportaya.plataforma.dominio.ErrorDeNegocio e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU28-30/32/34 son conflictos; AP-CU28-33 es 403. La constancia invalida (31) sigue como regla de negocio (422). */
    @ExceptionHandler({
        bo.aportaya.entregas.aplicacion.ReenvioRechazado.Apagado.class,
        bo.aportaya.entregas.aplicacion.ReenvioRechazado.NoReenviable.class,
        bo.aportaya.entregas.aplicacion.ReenvioRechazado.PedidoCambiado.class
    })
    ResponseEntity<ErrorApi> reenvioEnConflicto(bo.aportaya.entregas.aplicacion.ReenvioRechazado e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorApi(e.codigo().valor(), e.getMessage(), e.detalle(), Traza.actual()));
    }

    @ExceptionHandler(bo.aportaya.entregas.aplicacion.ReenvioRechazado.MismaPersona.class)
    ResponseEntity<ErrorApi> reenvioMismaPersona(bo.aportaya.entregas.aplicacion.ReenvioRechazado.MismaPersona e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(OrdenVivaExistente.class)
    ResponseEntity<ErrorApi> ordenViva(OrdenVivaExistente e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorApi(e.codigo().valor(), e.getMessage(), e.detalle(), Traza.actual()));
    }
}
