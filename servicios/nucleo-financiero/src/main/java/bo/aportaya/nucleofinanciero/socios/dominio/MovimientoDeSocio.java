package bo.aportaya.nucleofinanciero.socios.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Una linea del libro de la cuenta del socio: el tipo de la transaccion dice si es venta, retiro o reversa. */
public record MovimientoDeSocio(
        UUID id,
        String sentido,
        BigDecimal monto,
        BigDecimal saldoPosterior,
        OffsetDateTime registradoEn,
        String tipoDeTransaccion,
        UUID origenId,
        Optional<UUID> compraId) {

    /** La posicion en la lista: el ultimo (registrado_en, id) devuelto. */
    public record Cursor(OffsetDateTime registradoEn, UUID id) {}
}
