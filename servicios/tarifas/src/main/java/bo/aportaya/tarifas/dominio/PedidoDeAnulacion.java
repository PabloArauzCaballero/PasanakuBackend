package bo.aportaya.tarifas.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** El pedido de anular una factura, con lo de la factura que hace falta para decidir. Sin datos de quien la recibio. */
public record PedidoDeAnulacion(
        UUID id,
        Factura factura,
        String motivo,
        String estado,
        UUID pedidaPor,
        OffsetDateTime pedidaEn,
        Optional<UUID> resueltaPor,
        Optional<OffsetDateTime> resueltaEn,
        Optional<String> motivoRechazo) {

    public static final String PEDIDA = "PEDIDA";
    public static final String APROBADA = "APROBADA";
    public static final String RECHAZADA = "RECHAZADA";

    public record Factura(
            UUID id,
            long numero,
            int sucursal,
            int puntoVenta,
            OffsetDateTime emitidaEn,
            BigDecimal monto,
            String moneda) {}

    public boolean laPidio(UUID quien) {
        return pedidaPor.equals(quien);
    }

    /** Ya quedo como se esta pidiendo y por la misma persona: repetirlo no cambia nada. */
    public boolean laResolvio(UUID quien, String como) {
        return estado.equals(como) && resueltaPor.filter(quien::equals).isPresent();
    }
}
