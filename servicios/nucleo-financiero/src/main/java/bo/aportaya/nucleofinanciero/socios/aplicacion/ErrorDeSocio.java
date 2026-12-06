package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.springframework.http.HttpStatus;

/**
 * Un rechazo de la billetera del socio con su estado HTTP del contrato 1.10.0: 403 (rol), 404 (no representa), 409
 * (bandera, cuenta sin verificar, cuenta de otro socio) y 503 (publicidad no respondio). Es un {@link ErrorDeNegocio}
 * para que el caso de uso y sus pruebas lo traten igual; {@link ErroresDeSocios} le pone el estado.
 */
public class ErrorDeSocio extends ErrorDeNegocio {

    private final HttpStatus estado;

    public ErrorDeSocio(HttpStatus estado, CodigoError codigo, String mensaje) {
        super(codigo, mensaje);
        this.estado = estado;
    }

    public HttpStatus estado() {
        return estado;
    }

    /** AP-CU148-02: sin saber quien pide no se muestra ni se mueve nada (falla cerrado). */
    static ErrorDeSocio noVerificable() {
        return new ErrorDeSocio(
                HttpStatus.SERVICE_UNAVAILABLE,
                CodigoError.de(148, 2),
                "No pudimos confirmar tu acceso al socio en este momento. Volve a intentar en unos minutos.");
    }

    /** 503: el servicio no puede guardar la cuenta (falta su configuracion): no es un problema del acceso de quien pide. */
    static ErrorDeSocio registroNoDisponible() {
        return new ErrorDeSocio(
                HttpStatus.SERVICE_UNAVAILABLE,
                CodigoError.de(148, 2),
                "El registro de la cuenta del negocio no esta disponible por ahora. Volve a intentar en unos minutos.");
    }

    /** 404 sin decir si el socio existe: contarlo ya seria filtrar que existe (BOLA). */
    static ErrorDeSocio noRepresenta() {
        return new ErrorDeSocio(
                HttpStatus.NOT_FOUND, CodigoError.de(148, 3), "No encontramos ese socio entre los tuyos.");
    }

    /** 404: el socio no tiene cuenta del negocio registrada (o no la tiene vigente). */
    static ErrorDeSocio sinCuenta() {
        return new ErrorDeSocio(
                HttpStatus.NOT_FOUND, CodigoError.de(148, 3), "Ese socio no tiene una cuenta del negocio registrada.");
    }
}
