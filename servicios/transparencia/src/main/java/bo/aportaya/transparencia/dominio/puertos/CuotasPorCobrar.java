package bo.aportaya.transparencia.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/** CU-72 · Si a un grupo todavia le queda alguna cuota por cobrar: sin ninguna, no hay otro aviso de periodo que esperar. */
@FunctionalInterface
public interface CuotasPorCobrar {

    /** Vacio = no se pudo saber. */
    Optional<Boolean> quedan(UUID grupoId);
}
