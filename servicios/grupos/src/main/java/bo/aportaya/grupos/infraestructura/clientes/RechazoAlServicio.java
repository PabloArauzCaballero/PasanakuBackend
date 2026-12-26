package bo.aportaya.grupos.infraestructura.clientes;

import org.slf4j.Logger;
import org.springframework.web.client.RestClientResponseException;

/** Un 401 o un 403 a la identidad de servicio de grupos es un error NUESTRO, no una caida del otro: se anota como tal. */
final class RechazoAlServicio {

    private RechazoAlServicio() {}

    static void registrar(Logger bitacora, String destino, Exception falla) {
        if (!(falla instanceof RestClientResponseException respondio)) {
            bitacora.warn("{} no contesto: {}", destino, falla.getClass().getSimpleName());
            return;
        }
        int estado = respondio.getStatusCode().value();
        if (estado == 401 || estado == 403) {
            bitacora.error("{} rechazo la cuenta de servicio de grupos: HTTP {}", destino, estado);
        } else {
            bitacora.warn("{} contesto HTTP {}", destino, estado);
        }
    }
}
