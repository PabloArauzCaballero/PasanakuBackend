package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** AP-CU180-01: la campana no existe. AP-CU182-01: el aviso que se dice haber tocado no es de quien lo informa. */
public class CampanaNoEncontrada extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public CampanaNoEncontrada() {
        this(180, "Esa campana no existe.");
    }

    private CampanaNoEncontrada(int cu, String mensaje) {
        super(CodigoError.de(cu, 1), mensaje);
    }

    static CampanaNoEncontrada elAviso() {
        return new CampanaNoEncontrada(182, "Ese aviso no existe.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
