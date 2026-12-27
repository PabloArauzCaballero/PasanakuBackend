package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** Un error de negocio que no sale como 422: el que no existe (404) y el que no le toca a quien pide (403). */
final class ErrorConEstado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;
    private final int estado;

    ErrorConEstado(int estado, CodigoError codigo, String mensaje) {
        super(codigo, mensaje);
        this.estado = estado;
    }

    @Override
    public int estadoHttp() {
        return estado;
    }
}
