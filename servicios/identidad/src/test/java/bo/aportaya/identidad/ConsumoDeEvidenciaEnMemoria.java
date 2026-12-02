package bo.aportaya.identidad;

import bo.aportaya.identidad.infraestructura.EvidenciaStepUpConsumidaRepositorio;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Doble DECLARADO del registro de consumo (regla 65): un conjunto en memoria con el mismo contrato que la tabla
 * ({@code true} la primera vez, {@code false} despues). El consumo real contra PostgreSQL, con {@code UNIQUE (jti)}, lo
 * prueba {@code EvidenciaStepUpConsumidaRepositorioTest}.
 */
final class ConsumoDeEvidenciaEnMemoria extends EvidenciaStepUpConsumidaRepositorio {
    private final Set<UUID> usados = new HashSet<>();

    ConsumoDeEvidenciaEnMemoria() {
        super(null);
    }

    @Override
    public boolean consumir(UUID jti, UUID usuarioId, String proposito, OffsetDateTime ahora, OffsetDateTime vence) {
        return usados.add(jti);
    }
}
