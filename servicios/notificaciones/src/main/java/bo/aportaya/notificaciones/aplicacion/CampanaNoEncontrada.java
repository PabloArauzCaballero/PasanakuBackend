package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * AP-CU180-01: la campana no existe. AP-CU182-01: el aviso que se dice haber tocado no es de quien lo informa.
 * AP-CU181-06: el cambio de politica no existe.
 */
public class CampanaNoEncontrada extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public CampanaNoEncontrada() {
        this(180, 1, "Esa campana no existe.");
    }

    private CampanaNoEncontrada(int cu, int numero, String mensaje) {
        super(CodigoError.de(cu, numero), mensaje);
    }

    static CampanaNoEncontrada elAviso() {
        return new CampanaNoEncontrada(182, 1, "Ese aviso no existe.");
    }

    static CampanaNoEncontrada laPropuesta() {
        return new CampanaNoEncontrada(181, 6, "Ese cambio no existe.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
