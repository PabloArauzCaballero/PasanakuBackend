package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-24 · la cabecera de un asiento del mayor tal como la lee un operador. */
public record AsientoDelLibro(
        UUID id,
        long numero,
        OffsetDateTime fecha,
        String glosa,
        String origenTipo,
        UUID origenId,
        Optional<UUID> grupoId,
        String estado,
        Optional<UUID> reversaDe,
        Optional<UUID> reversadoPor) {

    public record Linea(String codigo, String nombre, BigDecimal debe, BigDecimal haber, String moneda) {}
}
