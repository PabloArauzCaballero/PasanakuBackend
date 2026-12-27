package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-174. {@code asientoId} vacio: esa moneda no tiene cuenta. {@code pagadaEn}: cuando pago la persona, segun el banco. */
public record RecargaSinAcreditar(
        UUID id,
        UUID ordenId,
        UUID cuentaId,
        String transaccionProveedor,
        Dinero monto,
        MotivoSinAcreditar motivo,
        String estado,
        Optional<UUID> asientoId,
        OffsetDateTime pagadaEn,
        OffsetDateTime recibidaEn,
        Optional<OffsetDateTime> resueltaEn) {}
