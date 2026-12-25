package bo.aportaya.nucleofinanciero.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Lo que {@code publicidad} necesita saber del saldo apartado para una compra. */
public record RetencionDeCompra(UUID id, String estado, Optional<OffsetDateTime> expiraEn) {}
