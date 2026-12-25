package bo.aportaya.cumplimiento.dominio;

import bo.aportaya.cumplimiento.dominio.DevolucionDelReclamo.Devolucion;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * R-CON-10 · si una devolucion repara ESE reclamo: del mismo reclamo y persona, en la misma moneda, por lo reclamado y ya
 * autorizada por otra persona. Es el unico lugar donde se decide.
 */
public final class DevolucionQueCorresponde {

    /** Provisional: que alcance con autorizada, y no pagada, lo confirma el usuario. Hoy tarifas autoriza y ejecuta en un solo acto. */
    private static final Set<String> AUTORIZADA = Set.of("AUTORIZADA", "EJECUTADA");

    private DevolucionQueCorresponde() {}

    /** Por que no corresponde; vacio si corresponde. No distingue la ajena de la inexistente. */
    public static Optional<String> impedimento(Reclamado reclamado, String resultado, Devolucion d) {
        if (!reclamado.id().equals(d.reclamoId()) || !reclamado.usuarioId().equals(d.usuarioId())) {
            return Optional.of("Esa devolucion no es de este reclamo.");
        }
        if ("RECHAZADA".equals(d.estado())) {
            return Optional.of("Esa devolucion fue rechazada: hay que pedir otra.");
        }
        if (!AUTORIZADA.contains(d.estado())) {
            return Optional.of("Esa devolucion todavia espera que otra persona la autorice.");
        }
        if (reclamado.monto() == null) {
            return Optional.empty();
        }
        if (reclamado.moneda() == null) {
            return Optional.of("El reclamo no dice en que moneda es el monto: no se puede comparar con la devolucion.");
        }
        if (!reclamado.moneda().equals(d.moneda())) {
            return Optional.of("La devolucion no esta en la moneda del reclamo.");
        }
        int comparado = d.monto().compareTo(reclamado.monto());
        if (comparado > 0 || (comparado < 0 && "FAVORABLE".equals(resultado))) {
            return Optional.of("La devolucion no es por el monto reclamado.");
        }
        return Optional.empty();
    }

    /** Lo que se reclamo. {@code moneda} nula en los reclamos de antes: no se supone ninguna (regla 91.1.2). */
    public record Reclamado(UUID id, UUID usuarioId, BigDecimal monto, String moneda) {}
}
