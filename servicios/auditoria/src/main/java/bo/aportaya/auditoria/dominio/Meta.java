package bo.aportaya.auditoria.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * La meta de un indicador para un periodo (D1): la propone el dueño del area y la aprueba otra persona, antes de que el
 * periodo empiece. Aprobada no cambia.
 */
public record Meta(
        UUID id,
        String codigo,
        String unidad,
        String periodo,
        BigDecimal valor,
        boolean aprobada,
        UUID propuestaPor,
        OffsetDateTime propuestaEn,
        UUID aprobadaPor,
        OffsetDateTime aprobadaEn,
        int version) {}
