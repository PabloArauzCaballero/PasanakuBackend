package bo.aportaya.transparencia.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * D10: lo que un grupo dejo en {@code evento_reputacion}, SOLO agregado. Nunca se lee {@code usuario_id} hacia afuera:
 * se cuenta con {@code count(DISTINCT usuario_id)} y el identificador no sale de la consulta.
 */
@Component
public class ResumenDeGrupoRepositorio {

    public Totales totalesDelGrupo(DSLContext dsl, UUID grupoId) {
        var f = dsl.fetchOne(
                """
                SELECT count(*) AS hechos,
                       count(*) FILTER (WHERE impacto > 0) AS suman,
                       count(*) FILTER (WHERE impacto < 0) AS restan,
                       count(DISTINCT usuario_id) AS personas
                  FROM transparencia.evento_reputacion
                 WHERE grupo_id = ?
                """,
                grupoId);
        return new Totales(
                f.get("hechos", Long.class),
                f.get("suman", Long.class),
                f.get("restan", Long.class),
                f.get("personas", Long.class));
    }

    /** Solo los tipos que ocurrieron, de mayor a menor cantidad y con el tipo como desempate estable. */
    public List<PorTipo> porTipo(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT tipo, count(*) AS cantidad
                          FROM transparencia.evento_reputacion
                         WHERE grupo_id = ?
                         GROUP BY tipo
                         ORDER BY count(*) DESC, tipo ASC
                        """,
                        grupoId)
                .map(r -> new PorTipo(r.get("tipo", String.class), r.get("cantidad", Long.class)));
    }

    public record Totales(long hechos, long suman, long restan, long personas) {}

    public record PorTipo(String tipo, long cantidad) {}
}
