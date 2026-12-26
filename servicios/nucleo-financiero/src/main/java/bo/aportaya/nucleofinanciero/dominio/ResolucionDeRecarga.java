package bo.aportaya.nucleofinanciero.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-174 · como propone una persona de Tesoreria resolver una recarga sin acreditar. */
public record ResolucionDeRecarga(
        UUID id,
        UUID recargaSinAcreditarId,
        String accion,
        String motivo,
        String estado,
        UUID propuestaPor,
        OffsetDateTime propuestaEn) {}
