package bo.aportaya.aportes.dominio;

import java.time.Instant;
import java.util.Set;

/**
 * Cuándo una orden de cobro todavía acepta un pago (H3.S1.M1, D-flujo QR). Es pura: no toca la base.
 *
 * <p>El borde es exclusivo del lado del vencimiento: en el instante exacto {@code expira_en} la orden ya NO acepta
 * pagos. Solo se paga una orden que nadie pagó, anuló ni dejó vencer.
 */
public final class VigenciaDeOrdenDeCobro {

    /** Estados en los que la orden sigue abierta (el resto es terminal). */
    public static final Set<String> ESTADOS_ABIERTOS = Set.of("GENERADA", "ENTREGADA", "ESCANEADA");

    private VigenciaDeOrdenDeCobro() {}

    public static boolean aceptaPagos(String estado, Instant expiraEn, Instant ahora) {
        return ESTADOS_ABIERTOS.contains(estado) && ahora.isBefore(expiraEn);
    }
}
