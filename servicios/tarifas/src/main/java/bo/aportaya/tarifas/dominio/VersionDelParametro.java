package bo.aportaya.tarifas.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * CU-132 · Una versión de un parámetro: PROPUESTA, APROBADA o RECHAZADA. Lo resuelto no se edita (R-TAR-16). La
 * rechazada lleva quién la rechazó y por qué (R-TAR-14, L10).
 */
public record VersionDelParametro(
        UUID id,
        UUID parametroId,
        String codigo,
        Optional<String> nivel,
        BigDecimal valor,
        Optional<String> moneda,
        OffsetDateTime vigenteDesde,
        String procedenciaFuente,
        String procedenciaReferencia,
        LocalDate procedenciaFecha,
        UUID propuestoPor,
        Optional<UUID> aprobadoPor,
        String estado,
        Optional<UUID> rechazadoPor,
        Optional<String> motivoRechazo) {

    /** Una versión sin rechazo (PROPUESTA o APROBADA): la forma de antes de L10. */
    public VersionDelParametro(
            UUID id,
            UUID parametroId,
            String codigo,
            Optional<String> nivel,
            BigDecimal valor,
            Optional<String> moneda,
            OffsetDateTime vigenteDesde,
            String procedenciaFuente,
            String procedenciaReferencia,
            LocalDate procedenciaFecha,
            UUID propuestoPor,
            Optional<UUID> aprobadoPor,
            String estado) {
        this(
                id,
                parametroId,
                codigo,
                nivel,
                valor,
                moneda,
                vigenteDesde,
                procedenciaFuente,
                procedenciaReferencia,
                procedenciaFecha,
                propuestoPor,
                aprobadoPor,
                estado,
                Optional.empty(),
                Optional.empty());
    }
}
