package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** AP-CU180-01: la campana, o el aviso que se dice haber tocado, no existe para quien pregunta. */
public class CampanaNoEncontrada extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public CampanaNoEncontrada() {
        super(CodigoError.de(180, 1), "Esa campana no existe.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
