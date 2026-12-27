package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** No existe, o no es de quien pregunta: se contesta igual para no enumerar lo ajeno (regla 90.1.3). */
public class AnuncioNoEncontrado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public AnuncioNoEncontrado(String mensaje) {
        super(CodigoError.de(183, 4), mensaje);
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
