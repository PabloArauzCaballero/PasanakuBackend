package bo.aportaya.aportes.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-173 · como propone una persona de Tesoreria resolver un pago sin aplicar. */
public record Resolucion(
        UUID id,
        UUID pagoSinAplicarId,
        String accion,
        String motivo,
        String estado,
        UUID propuestaPor,
        OffsetDateTime propuestaEn) {}
