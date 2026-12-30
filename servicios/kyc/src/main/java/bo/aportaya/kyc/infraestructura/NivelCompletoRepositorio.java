package bo.aportaya.kyc.infraestructura;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Las lecturas del pedido de nivel mas alto. La escritura es la misma de cualquier verificacion. */
@Repository
public class NivelCompletoRepositorio {

    /** El ultimo pedido de esa persona, si alguna vez lo hizo. */
    public Optional<UUID> ultimoPedido(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT id FROM kyc.verificacion_kyc WHERE usuario_id = ? AND nivel_solicitado = 'AVANZADO'
                         ORDER BY iniciada_en DESC, id DESC LIMIT 1
                        """,
                        usuarioId)
                .map(f -> f.get(0, UUID.class));
    }

    /** El documento aprobado y sin vencer con el que se pide: no se vuelve a declarar. */
    public Optional<UUID> documentoAprobado(DSLContext dsl, UUID usuarioId, LocalDate hoy) {
        return dsl.fetchOptional(
                        """
                        SELECT id FROM kyc.documento_identidad
                         WHERE usuario_id = ? AND estado = 'APROBADA' AND fecha_expiracion >= ?::date
                         ORDER BY fecha_expiracion DESC, id LIMIT 1
                        """,
                        usuarioId,
                        hoy)
                .map(f -> f.get(0, UUID.class));
    }

    /** Que nivel pide cada expediente, para que quien revisa sepa que esta aprobando. */
    public Map<UUID, String> niveles(DSLContext dsl, Collection<UUID> verificaciones) {
        return dsl.fetch("SELECT id, nivel_solicitado FROM kyc.verificacion_kyc WHERE id = ANY (?::uuid[])", (Object)
                        verificaciones.toArray(UUID[]::new))
                .intoMap(f -> f.get(0, UUID.class), f -> f.get(1, String.class));
    }
}
