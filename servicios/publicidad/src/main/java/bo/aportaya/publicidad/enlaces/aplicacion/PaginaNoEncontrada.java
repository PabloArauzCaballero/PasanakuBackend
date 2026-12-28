package bo.aportaya.publicidad.enlaces.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** AP-CU186-09 · la pagina o la version no existe. */
public class PaginaNoEncontrada extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public PaginaNoEncontrada() {
        super(CodigoError.de(186, 9), "No encontramos esa página.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
