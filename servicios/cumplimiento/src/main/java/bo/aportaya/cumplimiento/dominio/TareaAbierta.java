package bo.aportaya.cumplimiento.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** R-CON-09 · la tarea que dejo en un reclamo su devolucion rechazada. {@code urgente}: a la persona ya se le contesto. */
public record TareaAbierta(
        UUID id,
        UUID reclamoId,
        String codigo,
        String origenClase,
        UUID devolucionId,
        String motivo,
        boolean retirada,
        UUID rechazadaPor,
        OffsetDateTime rechazadaEn,
        OffsetDateTime venceEn,
        String estado,
        UUID tomadaPor,
        OffsetDateTime tomadaEn,
        String decision,
        String nota,
        boolean urgente) {

    /** El cursor: la ultima fila leida, en el orden de la lista. */
    public record Desde(boolean urgente, OffsetDateTime venceEn, UUID id) {}

    public record Cuentas(int tareasVencidas, int reclamosPorVencer) {}

    public record Limite(UUID reclamoId, OffsetDateTime limiteVigente, boolean abierto, boolean porVencer) {}
}
