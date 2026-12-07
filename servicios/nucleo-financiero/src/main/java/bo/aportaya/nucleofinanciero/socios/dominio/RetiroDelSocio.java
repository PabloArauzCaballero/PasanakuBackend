package bo.aportaya.nucleofinanciero.socios.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Una orden de retiro de la cuenta del socio, tal como la ve su portal (destino solo enmascarado). */
public record RetiroDelSocio(
        UUID ordenRetiroId,
        String estado,
        BigDecimal monto,
        BigDecimal costo,
        BigDecimal neto,
        String moneda,
        Optional<String> destinoEnmascarado,
        OffsetDateTime solicitadoEn,
        Optional<OffsetDateTime> pagadoEn) {}
