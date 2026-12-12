package bo.aportaya.auditoria.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** A registered deployment as Sistemas › Despliegues reads it. */
public record DespliegueHecho(
        UUID id,
        String servicio,
        Optional<String> sha,
        String entorno,
        Optional<OffsetDateTime> iniciadoEn,
        OffsetDateTime terminadoEn,
        String resultado,
        String desplegadoPor,
        String origen) {}
