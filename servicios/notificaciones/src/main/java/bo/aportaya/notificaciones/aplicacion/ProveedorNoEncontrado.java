package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** AP-CU83-09: el proveedor o el cambio no existe. Sale 404 con el cuerpo de error de siempre. */
public class ProveedorNoEncontrado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public ProveedorNoEncontrado() {
        super(CodigoError.de(83, 9), "Ese proveedor o ese cambio no existe.");
    }

    @Override
    public int estadoHttp() {
        return 404;
    }
}
