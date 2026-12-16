package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** AP-CU80-13: the plantilla or the version does not exist. Leaves as 404 with the usual error body. */
public class PlantillaNoEncontrada extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public PlantillaNoEncontrada() {
        super(CodigoError.de(80, 13), "La plantilla o la version no existe.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
