package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** {@code 404 AP-CU185-09}: el enlace, o la propuesta dentro de ese enlace, no existe. */
public class EnlaceNoEncontrado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public EnlaceNoEncontrado() {
        super(CodigoError.de(185, 9), "No encontramos ese enlace.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
