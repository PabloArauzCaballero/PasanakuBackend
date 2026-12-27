package bo.aportaya.nucleofinanciero.socios.dominio;

import java.util.Optional;
import java.util.UUID;

/**
 * Si de un negocio puede salir plata hoy, segun {@code publicidad} (dueña del dato). Nunca dice por que no: es reservado.
 */
public interface FrenoDeSocios {

    /** Vacio si no se pudo saber: entonces no sale plata. */
    Optional<Freno> consultar(UUID socioId);

    /** @param version crece con cada cambio y puede saltear numeros; vale la mas alta. */
    record Freno(boolean frenado, long version) {

        public Freno {
            if (version < 0) {
                throw new IllegalArgumentException("La version del aviso no puede ser negativa");
            }
        }
    }
}
