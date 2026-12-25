package bo.aportaya.cumplimiento.cribados.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** R-UIF-25 · como esta el control de personas y que lleva contado. */
public record SituacionDelControl(Optional<Estado> estado, Conteo conteo) {

    public record Estado(
            boolean encendido,
            boolean aplica,
            Optional<OffsetDateTime> desde,
            Optional<UUID> propuestoPor,
            Optional<OffsetDateTime> propuestoEn) {}

    /** Solo cantidades: ni quienes ni con que coinciden. */
    public record Conteo(
            int personas,
            int fuertes,
            int aRevisar,
            int sinDocumento,
            int esperando,
            Optional<OffsetDateTime> esperandoDesde,
            boolean recorridoCompleto) {}
}
