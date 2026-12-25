package bo.aportaya.publicidad.socios.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Quien es parte de un negocio (R-PUB-35). La regla vive en la base, que la vuelve a exigir en cada decision. */
@Component
public class PartesDelNegocioRepositorio {

    /** Un dueno declarado con el que todavia no se comparo a esa persona. */
    public record DuenoSinComparar(UUID id, String nombre, String documento) {
        @Override
        public String toString() {
            return "DuenoSinComparar[" + id + "]";
        }
    }

    public boolean esParte(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOne("SELECT publicidad.es_parte_del_negocio(?::uuid, ?::uuid) AS es_parte", socioId, usuarioId)
                .get("es_parte", Boolean.class);
    }

    /** Tambien los ya sustituidos: quien dejo de figurar para poder decidir sigue sin poder. */
    public List<DuenoSinComparar> duenosSinComparar(DSLContext dsl, UUID socioId, UUID personaId) {
        return dsl.fetch(
                        """
                        SELECT b.id, b.nombre, b.documento FROM publicidad.beneficiario_final_socio b
                         WHERE b.socio_comercial_id = ?::uuid
                           AND NOT EXISTS (
                               SELECT 1 FROM publicidad.posible_vinculo_negocio v
                                 JOIN publicidad.beneficiario_final_socio visto ON visto.id = v.beneficiario_final_socio_id
                                WHERE v.persona_id = ?::uuid AND v.socio_comercial_id = b.socio_comercial_id
                                  AND visto.documento = b.documento)
                         ORDER BY b.declarado_en, b.id
                        """,
                        socioId,
                        personaId)
                .map(f -> new DuenoSinComparar(
                        f.get("id", UUID.class), f.get("nombre", String.class), f.get("documento", String.class)));
    }

    /** Dos pedidos a la vez abren uno solo. */
    public void abrirCaso(
            DSLContext dsl, UUID socioId, UUID beneficiarioId, UUID personaId, String parecido, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.posible_vinculo_negocio
                    (socio_comercial_id, beneficiario_final_socio_id, persona_id, parecido, estado, abierto_en)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?, 'ABIERTO', ?::timestamptz)
                ON CONFLICT DO NOTHING
                """,
                socioId,
                beneficiarioId,
                personaId,
                parecido,
                ahora);
    }
}
