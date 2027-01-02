package bo.aportaya.aportes.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Una cuota que todavia se debe, para recordarla: solo identificadores, importe y vencimiento. */
public record ObligacionPorVencer(
        UUID obligacionId, UUID grupoId, UUID participanteId, BigDecimal saldo, String moneda, LocalDate vence) {

    /** Desde donde sigue la pagina: (vencimiento, id). */
    public record Cursor(LocalDate vencimiento, UUID id) {}
}
