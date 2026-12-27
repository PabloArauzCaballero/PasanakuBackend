package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Un retiro sin terminar, como lo ve Tesoreria: sin nombre, cuenta ni destino. */
public record RetiroPendiente(
        UUID ordenId,
        boolean deNegocio,
        String estado,
        Dinero neto,
        OffsetDateTime solicitadoEn,
        Optional<OffsetDateTime> noAntesDe) {

    /** Desde donde seguir la lista. */
    public record Cursor(OffsetDateTime solicitadoEn, UUID ordenId) {}
}
