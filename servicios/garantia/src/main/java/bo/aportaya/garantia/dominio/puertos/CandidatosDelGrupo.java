package bo.aportaya.garantia.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * CU-66 · quien es, en que grupo esta y si esta al dia el participante que entraria en un reemplazo. Lo afirma {@code grupos}
 * (regla 98.1). Vacio = ese participante no existe. Si {@code grupos} no contesta, lanza: no es lo mismo que no existir.
 */
public interface CandidatosDelGrupo {

    record Candidato(UUID participanteId, UUID usuarioId, UUID grupoId, boolean vigente) {}

    Optional<Candidato> candidato(UUID participanteId);
}
