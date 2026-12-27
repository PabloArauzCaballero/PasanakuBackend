package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.Companero;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-12 · a que companero se le quiere transferir. */
@Component
public class CompaneroRepositorio {

    private static final String SELECCION =
            """
            SELECT DISTINCT ON (p.usuario_id) p.usuario_id, p.id = ANY (?::uuid[]) AS recibe, g.nombre AS grupo,
            """
                    + NombreVisible.DE_P
                    + """
             AS nombre
              FROM grupos.participante p
              LEFT JOIN grupos.grupo g ON g.id = p.grupo_id
            """;

    /**
     * Las participaciones activas de los grupos de quien pregunta, la suya incluida. Con SU politica de fila
     * ({@code pol_participante_companero}), sin elevar: es ella la que decide a quien se le puede transferir.
     */
    public UUID[] participacionesQueVe(DSLContext dsl) {
        return dsl.fetch("SELECT p.id FROM grupos.participante p WHERE p.estado = 'ACTIVO'")
                .getValues(0, UUID.class)
                .toArray(UUID[]::new);
    }

    /**
     * Las personas de esos grupos que se ven con ese nombre: hasta dos. Cuentan todas las que la lista del grupo muestra, tambien
     * las que todavia no pueden recibir. El nombre con que alguien pidio entrar solo lo lee el sistema; es el que la lista ya
     * muestra.
     */
    public List<Encontrado> conEseNombre(DSLContext dsl, UUID[] queVe, String nombre, UUID yo, boolean conmigo) {
        return dsl.fetch(
                        SELECCION
                                + """
                 WHERE p.grupo_id IN (SELECT v.grupo_id FROM grupos.participante v WHERE v.id = ANY (?::uuid[]))
                   AND (? OR p.usuario_id <> ?)
                   AND (p.estado = 'ACTIVO' OR EXISTS (SELECT 1 FROM grupos.cupo c WHERE c.participante_id = p.id))
                   AND
                """
                                + NombreVisible.comparable(NombreVisible.DE_P)
                                + " = "
                                + NombreVisible.comparable("?::text")
                                + """

                 ORDER BY p.usuario_id, recibe DESC, g.nombre, p.id
                 LIMIT 2
                """,
                        queVe,
                        queVe,
                        conmigo,
                        yo,
                        nombre)
                .map(CompaneroRepositorio::encontrado);
    }

    /** El de esa participacion, si es de un companero que puede recibir. */
    public Optional<Companero> elDe(DSLContext dsl, UUID[] queVe, UUID participante, UUID yo) {
        return dsl.fetchOptional(
                        SELECCION + " WHERE p.id = ? AND p.id = ANY (?::uuid[]) AND p.usuario_id <> ?",
                        queVe,
                        participante,
                        queVe,
                        yo)
                .map(f -> encontrado(f).companero());
    }

    private static Encontrado encontrado(Record f) {
        return new Encontrado(
                new Companero(
                        f.get("usuario_id", UUID.class), f.get("nombre", String.class), f.get("grupo", String.class)),
                Boolean.TRUE.equals(f.get("recibe", Boolean.class)));
    }

    /** {@code recibe}: hoy se le puede transferir. */
    public record Encontrado(Companero companero, boolean recibe) {}
}
