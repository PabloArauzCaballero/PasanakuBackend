package bo.aportaya.auditoria.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** A registered backup with its latest successful restore test of the same file, derived by sha256. */
public record RespaldoHecho(
        UUID id,
        String origen,
        String archivo,
        long tamanoBytes,
        String sha256,
        String resultado,
        OffsetDateTime tomadoEn,
        Optional<OffsetDateTime> ultimaRestauracionProbadaEn) {}
