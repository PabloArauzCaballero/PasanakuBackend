package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Lo que la pantalla de la empresa lee o registra. */
public record RendicionPresentada(
        UUID id,
        String motivo,
        String moneda,
        OffsetDateTime registradaEn,
        boolean propia,
        String estado,
        String respuesta,
        List<GastoDeRendicion> gastos) {

    public BigDecimal total() {
        return gastos.stream().map(GastoDeRendicion::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
