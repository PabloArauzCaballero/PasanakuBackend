package bo.aportaya.tarifas.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Una propuesta de tarifario tal como está guardada. */
public record Propuesta(
        UUID id,
        UUID tarifarioBaseId,
        String codigo,
        String nombre,
        String tipoCambio,
        int diasPreaviso,
        String actaComite,
        String urlPublicacion,
        String hashDocumento,
        String canalAviso,
        boolean permiteRescisionSinCosto,
        BigDecimal deltaIngresoEstimado,
        String moneda,
        int usuariosImpactados,
        String estado,
        UUID propuestaPor,
        OffsetDateTime propuestaEn,
        UUID resueltaPor,
        OffsetDateTime resueltaEn,
        String motivoDevolucion,
        UUID tarifarioId) {}
