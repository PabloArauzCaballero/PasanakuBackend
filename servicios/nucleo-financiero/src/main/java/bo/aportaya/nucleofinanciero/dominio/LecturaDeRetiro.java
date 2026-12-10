package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que el aprobador lee de una orden de retiro para dar la segunda firma (EJEC10): datos puros. El destino va
 * ENMASCARADO; el numero, el documento del titular y el token del proveedor no salen de la base.
 */
public record LecturaDeRetiro(
        UUID ordenRetiroId,
        String estado,
        UUID cuentaBilleteraId,
        UUID solicitadaPor,
        BigDecimal solicitado,
        BigDecimal costo,
        BigDecimal neto,
        String moneda,
        boolean mfaVerificado,
        boolean requiereDobleAprobacion,
        OffsetDateTime solicitadaEn,
        OffsetDateTime ventanaEnfriamientoHasta,
        UUID aprobadaPor,
        UUID titularId,
        String destinoTipo,
        String destinoEntidad,
        String destinoEnmascarado,
        String titularNombre,
        boolean titularCoincide,
        String destinoMoneda,
        OffsetDateTime destinoVerificadoEn,
        OffsetDateTime destinoBloqueadoHasta,
        String motivoRetencion) {}
