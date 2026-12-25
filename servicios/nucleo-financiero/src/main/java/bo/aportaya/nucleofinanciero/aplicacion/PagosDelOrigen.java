package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.AsientoDelOrigen;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Los pagos de una misma entrega segun el mayor, en orden: el primero, y los que salieron despues de cada devolucion del banco.
 * El pago y su devolucion llegan por temas distintos y sin orden entre si: por el numero se sabe si un aviso es un pago nuevo,
 * uno repetido o uno que se adelanto.
 */
final class PagosDelOrigen {

    private final List<AsientoDelOrigen> asientos;

    /** Los asientos de ese origen, por numero ascendente. */
    PagosDelOrigen(List<AsientoDelOrigen> asientos) {
        this.asientos = asientos;
    }

    /** El asiento del pago numero {@code n}, contando desde 1. */
    Optional<UUID> pago(int n) {
        return asientos.stream()
                .filter(a -> a.asientoReversaId() == null)
                .skip(n - 1L)
                .findFirst()
                .map(AsientoDelOrigen::id);
    }

    /** El contra-asiento de un pago devuelto. */
    Optional<UUID> contraDe(UUID asientoId) {
        return asientos.stream()
                .filter(a -> asientoId.equals(a.asientoReversaId()))
                .findFirst()
                .map(AsientoDelOrigen::id);
    }

    /** ¿Le toca asentarse al pago {@code n}? Solo si el anterior ya esta en el mayor y devuelto. */
    boolean toca(int n) {
        return n == 1 || pago(n - 1).flatMap(this::contraDe).isPresent();
    }
}
