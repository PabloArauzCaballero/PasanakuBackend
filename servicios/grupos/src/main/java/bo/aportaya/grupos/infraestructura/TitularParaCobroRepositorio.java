package bo.aportaya.grupos.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-21 · de quien es hoy una participacion, para el pago automatico de su cuota. */
public final class TitularParaCobroRepositorio {

    public record Titular(UUID usuarioId, String grupoNombre, int periodoNumero) {}

    /**
     * Vacio si no existe, si el periodo es de otro grupo o si la persona no firmo o ya no participa. La lista de estados es
     * cerrada: uno nuevo no se cobra hasta que alguien lo decida.
     */
    public Optional<Titular> titular(DSLContext dsl, UUID participanteId, UUID periodoId) {
        return dsl.fetchOptional(
                        """
                        SELECT p.usuario_id, g.nombre, q.numero FROM grupos.participante p
                          JOIN grupos.periodo q ON q.grupo_id = p.grupo_id
                          JOIN grupos.grupo g ON g.id = p.grupo_id
                         WHERE p.id = ? AND q.id = ?
                           AND p.estado IN ('ACTIVO', 'EN_MORA', 'SUSPENDIDO')
                        """,
                        participanteId,
                        periodoId)
                .map(f -> new Titular(f.get(0, UUID.class), f.get(1, String.class), f.get(2, Integer.class)));
    }
}
