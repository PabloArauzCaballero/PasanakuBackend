package bo.aportaya.publicidad.socios.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Quien es parte de un negocio (R-PUB-35). La regla vive en la base, que la vuelve a exigir en cada decision. */
@Component
public class PartesDelNegocioRepositorio {

    /** Un dueno declarado del que todavia no se sabe que usuario es. */
    public record DuenoSinIdentificar(UUID id, String nombre) {}

    public boolean esParte(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOne("SELECT publicidad.es_parte_del_negocio(?::uuid, ?::uuid) AS es_parte", socioId, usuarioId)
                .get("es_parte", Boolean.class);
    }

    /** Tambien los ya sustituidos: quien dejo de figurar para poder decidir sigue sin poder. */
    public List<DuenoSinIdentificar> duenosSinIdentificar(DSLContext dsl, UUID socioId) {
        return dsl.fetch(
                        """
                        SELECT id, nombre FROM publicidad.beneficiario_final_socio
                         WHERE socio_comercial_id = ?::uuid AND usuario_dueno_id IS NULL
                        """,
                        socioId)
                .map(f -> new DuenoSinIdentificar(f.get("id", UUID.class), f.get("nombre", String.class)));
    }

    public void identificar(DSLContext dsl, UUID beneficiarioId, UUID usuarioId) {
        dsl.execute(
                """
                UPDATE publicidad.beneficiario_final_socio SET usuario_dueno_id = ?::uuid
                 WHERE id = ?::uuid AND usuario_dueno_id IS NULL
                """,
                usuarioId,
                beneficiarioId);
    }
}
