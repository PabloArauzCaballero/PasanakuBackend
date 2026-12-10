package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * El avance en tutoriales (ADR-045), con SQL plano sobre {@code identidad.progreso_tutorial}. Toda consulta lleva el
 * {@code usuario_id} de la sesion ademas de la politica de fila: dos barreras para que una no sea la unica.
 *
 * <p>No hay DELETE: el rol del servicio no lo tiene (append-only de hecho para el resto de la tabla de identidad), asi que
 * reiniciar deja la fila en {@code pendiente} y el listado no la devuelve.
 */
@Repository
public class ProgresoDeTutorialRepositorio {

    /** Una fila tal como viaja: sin el dueño, que es el de la sesion. */
    public record Fila(
            String tutorialId,
            String version,
            String estado,
            String pasoId,
            int indice,
            OffsetDateTime iniciadoEn,
            OffsetDateTime terminadoEn,
            OffsetDateTime ultimaInteraccion,
            int repeticiones) {}

    private static final String COLUMNAS =
            "tutorial_id, version, estado, paso_id, indice, iniciado_en, terminado_en, ultima_interaccion, repeticiones";

    public List<Fila> listar(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        "SELECT " + COLUMNAS + " FROM identidad.progreso_tutorial"
                                + " WHERE usuario_id = ? AND estado <> 'pendiente' ORDER BY tutorial_id LIMIT 200",
                        usuarioId)
                .map(ProgresoDeTutorialRepositorio::fila);
    }

    /**
     * Upsert por (usuario, tutorial). Un avance nunca baja {@code repeticiones} ni mueve {@code iniciado_en} de un
     * tutorial en curso; si la fila estaba reiniciada ({@code pendiente}) arranca de nuevo con las fechas nuevas.
     */
    public Fila guardar(DSLContext dsl, UUID usuarioId, Fila f) {
        Record r = dsl.fetchOne(
                """
                INSERT INTO identidad.progreso_tutorial
                  (usuario_id, tutorial_id, version, estado, paso_id, indice, iniciado_en, terminado_en,
                   ultima_interaccion, repeticiones)
                VALUES (?, ?, ?, ?, ?, ?, CAST(? AS timestamptz), CAST(? AS timestamptz), CAST(? AS timestamptz), ?)
                ON CONFLICT (usuario_id, tutorial_id) DO UPDATE SET
                  version = EXCLUDED.version,
                  estado = EXCLUDED.estado,
                  paso_id = EXCLUDED.paso_id,
                  indice = EXCLUDED.indice,
                  iniciado_en = CASE WHEN progreso_tutorial.estado = 'pendiente'
                                     THEN EXCLUDED.iniciado_en ELSE progreso_tutorial.iniciado_en END,
                  terminado_en = EXCLUDED.terminado_en,
                  ultima_interaccion = EXCLUDED.ultima_interaccion,
                  repeticiones = CASE WHEN progreso_tutorial.estado = 'pendiente'
                                      THEN EXCLUDED.repeticiones
                                      ELSE GREATEST(progreso_tutorial.repeticiones, EXCLUDED.repeticiones) END
                RETURNING tutorial_id, version, estado, paso_id, indice, iniciado_en, terminado_en,
                          ultima_interaccion, repeticiones
                """,
                usuarioId,
                f.tutorialId(),
                f.version(),
                f.estado(),
                f.pasoId(),
                f.indice(),
                texto(f.iniciadoEn()),
                texto(f.terminadoEn()),
                texto(f.ultimaInteraccion()),
                f.repeticiones());
        return fila(r);
    }

    /** Deja el tutorial como si nunca se hubiera empezado. Sin fila no hace nada. */
    public void reiniciar(DSLContext dsl, UUID usuarioId, String tutorialId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.progreso_tutorial
                   SET estado = 'pendiente', paso_id = NULL, indice = 0, terminado_en = NULL,
                       repeticiones = 0, ultima_interaccion = CAST(? AS timestamptz)
                 WHERE usuario_id = ? AND tutorial_id = ? AND estado <> 'pendiente'
                """,
                texto(ahora),
                usuarioId,
                tutorialId);
    }

    /** El instante como texto ISO: el SQL plano no sabe de que tipo es un parametro nulo, el CAST si. */
    private static String texto(OffsetDateTime t) {
        return t == null ? null : t.toString();
    }

    private static Fila fila(Record r) {
        return new Fila(
                r.get("tutorial_id", String.class),
                r.get("version", String.class),
                r.get("estado", String.class),
                r.get("paso_id", String.class),
                r.get("indice", Integer.class),
                r.get("iniciado_en", OffsetDateTime.class),
                r.get("terminado_en", OffsetDateTime.class),
                r.get("ultima_interaccion", OffsetDateTime.class),
                r.get("repeticiones", Integer.class));
    }
}
