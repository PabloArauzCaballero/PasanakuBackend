package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.Entrega;
import java.net.ConnectException;
import java.net.http.HttpConnectTimeoutException;

/** Que tan seguro es que un push no salio. Ante la duda, pudo haber salido. */
final class FallaDePush {

    private FallaDePush() {}

    /** Un 4xx es un rechazo; un 5xx es un error del proveedor, que pudo haber alcanzado a encolarlo. */
    static Entrega porEstado(int estado) {
        return estado >= 400 && estado < 500 ? Entrega.noDisponible() : Entrega.conError();
    }

    /** Si ni siquiera hubo conexion, el aviso no salio de aca. Cualquier otro corte pudo ser despues de recibirlo. */
    static Entrega porExcepcion(Exception falla) {
        return falla instanceof ConnectException || falla instanceof HttpConnectTimeoutException
                ? Entrega.noDisponible()
                : Entrega.sinRespuesta();
    }
}
