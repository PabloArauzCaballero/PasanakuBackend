package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Una transaccion aplicada del libro, con la persona titular si la tiene. */
public record OperacionDelLibro(
        UUID id, long secuencia, String tipo, Optional<UUID> titularId, Dinero monto, OffsetDateTime ocurridaEn) {}
