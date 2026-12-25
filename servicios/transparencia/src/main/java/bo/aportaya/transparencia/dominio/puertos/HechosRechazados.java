package bo.aportaya.transparencia.dominio.puertos;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Map;

/**
 * CU-72 · El dueno de los hechos contesto que el pedido no vale (periodo fuera de tope, identidad sin permiso). No es una
 * caida: el mismo pedido va a fallar siempre, asi que no se reintenta y no se le dice a nadie que espere.
 */
public class HechosRechazados extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public HechosRechazados(String dueno, int estado, String codigo) {
        super(
                CodigoError.de(72, 4),
                "El servicio " + dueno + " rechazo el pedido de hechos (" + codigo
                        + "): no se sella. Reintentar no lo arregla; hay que revisar el pedido.",
                Map.of("servicio", dueno, "estado", estado, "codigo", codigo));
    }
}
