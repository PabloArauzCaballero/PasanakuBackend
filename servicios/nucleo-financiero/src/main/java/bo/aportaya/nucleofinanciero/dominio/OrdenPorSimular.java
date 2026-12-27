package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

/**
 * Una recarga o un retiro que espera la respuesta del proveedor de prueba, visto por un operador.
 *
 * @param interesados quien la pidio y el titular de la billetera: ninguno de los dos puede darla por terminada como operador.
 */
public record OrdenPorSimular(
        UUID ordenId, String estado, Dinero monto, OffsetDateTime solicitadaEn, Set<UUID> interesados) {

    public OrdenPorSimular {
        interesados = Set.copyOf(interesados);
    }

    public boolean esDe(UUID usuarioId) {
        return interesados.contains(usuarioId);
    }
}
