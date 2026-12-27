package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** CU-230 · el caso no existe: 404. */
public class CasoContableNoEncontrado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public CasoContableNoEncontrado() {
        super(CodigoError.de(230, 1), "Ese caso no existe.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
