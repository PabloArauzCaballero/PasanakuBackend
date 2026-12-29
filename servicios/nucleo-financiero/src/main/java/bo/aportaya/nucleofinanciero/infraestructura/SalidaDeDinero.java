package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import java.util.Set;

/** Si puede salir dinero de una billetera, y lo unico que se le dice a la persona cuando no. Lo que entra no lo mira. */
public final class SalidaDeDinero {

    /** El mismo texto por el estado de la cuenta o por un control: no distingue cual. */
    public static final String NO_DISPONIBLE =
            "Tu billetera no puede hacer esta operacion por ahora. Si lo necesitas, escribile a soporte.";

    private SalidaDeDinero() {}

    public static boolean puedeSacar(Cuenta cuenta) {
        return cuenta.operativa() && cuenta.salidasHabilitadas();
    }

    public static boolean puedePagarCuota(Cuenta cuenta) {
        return cuenta.operativa() && cuenta.cuotaHabilitada();
    }

    /** Un retiro tambien vacia una cuenta que se esta cerrando, y el bloqueo de autoridad tiene su propio rechazo. */
    public static boolean puedeRetirar(Cuenta cuenta) {
        return cuenta.salidasHabilitadas()
                && !Set.of("LIMITADA", "CONGELADA", "CERRADA").contains(cuenta.estado());
    }
}
