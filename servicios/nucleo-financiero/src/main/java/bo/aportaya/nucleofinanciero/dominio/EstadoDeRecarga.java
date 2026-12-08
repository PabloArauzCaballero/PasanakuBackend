package bo.aportaya.nucleofinanciero.dominio;

import java.util.Map;
import java.util.Set;

/**
 * El estado de una orden de recarga, con las transiciones permitidas explicitas en Java.
 *
 * <p>{@code ck_orden_recarga_estado} (`sql/10_tablas/10_billetera_custodia/orden_recarga.sql:28`) fija los
 * valores posibles pero no dice QUE puede llegar a QUE. Esta clase es esa tabla: una orden vencida o
 * rechazada no se acredita nunca (el pago que llega tarde es una discrepancia, no una acreditacion).
 */
public enum EstadoDeRecarga {
    PENDIENTE,
    ACREDITADA,
    RECHAZADA,
    EXPIRADA,
    REVERSADA;

    private static final Map<EstadoDeRecarga, Set<EstadoDeRecarga>> TRANSICIONES = Map.of(
            PENDIENTE, Set.of(ACREDITADA, RECHAZADA, EXPIRADA),
            ACREDITADA, Set.of(REVERSADA),
            RECHAZADA, Set.of(),
            EXPIRADA, Set.of(),
            REVERSADA, Set.of());

    /** ¿Puede este estado pasar directamente al destino? Nunca implicito, siempre la tabla. */
    public boolean puedePasarA(EstadoDeRecarga destino) {
        return TRANSICIONES.getOrDefault(this, Set.of()).contains(destino);
    }

    public boolean esFinal() {
        return this != PENDIENTE;
    }

    /** Lee el valor de la base; un valor que el CHECK no admite es un defecto, no un caso a tolerar. */
    public static EstadoDeRecarga de(String valor) {
        try {
            return valueOf(valor);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("Estado de recarga desconocido.", e);
        }
    }
}
