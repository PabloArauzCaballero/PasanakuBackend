package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Un pago de un recargo por mora que no correspondia (CU-25) y todavia no volvio. {@code monto} es lo que falta devolver;
 * {@code pedido}, la devolucion que ya se pidio y espera a la segunda persona.
 */
public record RecargoImprocedente(
        UUID pagoId,
        UUID recargoId,
        UUID grupoId,
        Dinero monto,
        OffsetDateTime pagadoEn,
        String canal,
        Optional<Pedido> pedido) {

    public record Pedido(UUID reembolsoId, UUID pedidoPor, OffsetDateTime pedidoEn) {}
}
