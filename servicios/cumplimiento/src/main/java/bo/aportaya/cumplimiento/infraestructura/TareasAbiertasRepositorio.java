package bo.aportaya.cumplimiento.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code tarea_de_reclamo} para quien atiende: leerla, tomarla y resolverla (CU-52, R-CON-09). La politica de fila esconde la del
 * propio reclamo, y la condicion que hace valido cada cambio va en su {@code UPDATE}.
 */
@Component
public class TareasAbiertasRepositorio {

    /** SQL-SEGURO: literales de texto, sin entrada interpolada. «Urgente» se calcula al leer: a la persona ya se le contesto. */
    private static final String TAREA =
            """
            SELECT t.id, t.reclamo_id, r.codigo, t.origen_id, t.motivo, t.retirada, t.rechazada_por, t.rechazada_en, t.vence_en,
                   t.estado, t.tomada_por, t.tomada_en, t.decision, t.nota, r.fecha_respuesta IS NOT NULL AS urgente
              FROM cumplimiento.tarea_de_reclamo t
              JOIN cumplimiento.reclamo_cliente r ON r.id = t.reclamo_id
            """;

    private static final String ABIERTAS = TAREA
            + """
             WHERE t.estado <> 'RESUELTA'
               AND (?::uuid IS NULL OR t.reclamo_id = ?::uuid)
               AND (?::boolean IS NULL
                    OR (r.fecha_respuesta IS NULL, t.vence_en, t.id) > (NOT ?::boolean, ?::timestamptz, ?::uuid))
             ORDER BY r.fecha_respuesta IS NULL, t.vence_en, t.id
             LIMIT ?""";

    public List<Tarea> abiertas(DSLContext dsl, UUID reclamoId, Desde desde, int limite) {
        Boolean urgente = desde == null ? null : desde.urgente();
        return dsl.fetch(
                        ABIERTAS,
                        reclamoId,
                        reclamoId,
                        urgente,
                        urgente,
                        desde == null ? null : desde.venceEn(),
                        desde == null ? null : desde.id(),
                        limite)
                .map(TareasAbiertasRepositorio::tarea);
    }

    public Optional<Tarea> porId(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(TAREA + " WHERE t.id = ?::uuid", id).map(TareasAbiertasRepositorio::tarea);
    }

    /** La toma quien no la rechazo, si nadie la tiene; una vencida se le puede sacar a quien no la resolvio. */
    public boolean tomar(DSLContext dsl, UUID id, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.tarea_de_reclamo
                           SET estado = 'TOMADA', tomada_por = ?::uuid, tomada_en = ?::timestamptz
                         WHERE id = ?::uuid AND rechazada_por <> ?::uuid
                           AND (estado = 'PENDIENTE'
                                OR (estado = 'TOMADA' AND tomada_por <> ?::uuid AND vence_en < ?::timestamptz))
                        """,
                        quien,
                        ahora,
                        id,
                        quien,
                        quien,
                        ahora)
                == 1;
    }

    public boolean resolver(DSLContext dsl, UUID id, UUID quien, String decision, String nota, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.tarea_de_reclamo
                           SET estado = 'RESUELTA', resuelta_por = ?::uuid, resuelta_en = ?::timestamptz, decision = ?, nota = ?
                         WHERE id = ?::uuid AND estado = 'TOMADA' AND tomada_por = ?::uuid AND rechazada_por <> ?::uuid
                        """,
                        quien,
                        ahora,
                        decision,
                        nota,
                        id,
                        quien,
                        quien)
                == 1;
    }

    /** Las vencidas de las que todavia no se aviso, marcadas en el mismo acto: cada una se avisa una vez. */
    public List<UUID> avisarVencidas(DSLContext dsl, OffsetDateTime ahora, int tope) {
        return dsl.fetch(
                        """
                        UPDATE cumplimiento.tarea_de_reclamo SET avisada_en = ?::timestamptz
                         WHERE id IN (SELECT id FROM cumplimiento.tarea_de_reclamo
                                       WHERE estado <> 'RESUELTA' AND avisada_en IS NULL AND vence_en < ?::timestamptz
                                       ORDER BY vence_en, id LIMIT ? FOR UPDATE SKIP LOCKED)
                        RETURNING id
                        """,
                        ahora,
                        ahora,
                        tope)
                .map(f -> f.get("id", UUID.class));
    }

    /** Cuantas siguen vencidas y sin resolver, y cuantos reclamos abiertos vencen antes de {@code hasta}. */
    public Cuentas cuentas(DSLContext dsl, OffsetDateTime ahora, OffsetDateTime hasta) {
        return dsl.fetchSingle(
                        """
                        SELECT (SELECT count(*)::int FROM cumplimiento.tarea_de_reclamo
                                 WHERE estado <> 'RESUELTA' AND vence_en < ?::timestamptz) AS vencidas,
                               (SELECT count(*)::int FROM cumplimiento.reclamo_cliente
                                 WHERE estado IN ('INGRESADO', 'EN_ANALISIS')
                                   AND coalesce(plazo_prorrogado_hasta, plazo_respuesta)
                                       BETWEEN ?::timestamptz AND ?::timestamptz) AS por_vencer
                        """,
                        ahora,
                        ahora,
                        hasta)
                .map(f -> new Cuentas(f.get("vencidas", Integer.class), f.get("por_vencer", Integer.class)));
    }

    /** El limite vigente de esos reclamos; los que no existen, o no se pueden ver, no vienen. */
    public List<Limite> limites(DSLContext dsl, List<UUID> reclamos) {
        return dsl.fetch(
                        """
                        SELECT id, coalesce(plazo_prorrogado_hasta, plazo_respuesta) AS limite,
                               estado IN ('INGRESADO', 'EN_ANALISIS') AS abierto
                          FROM cumplimiento.reclamo_cliente WHERE id = ANY (?::uuid[]) ORDER BY id
                        """,
                        (Object) reclamos.toArray(UUID[]::new))
                .map(f -> new Limite(
                        f.get("id", UUID.class),
                        f.get("limite", OffsetDateTime.class),
                        f.get("abierto", Boolean.class)));
    }

    private static Tarea tarea(Record f) {
        return new Tarea(
                f.get("id", UUID.class),
                f.get("reclamo_id", UUID.class),
                f.get("codigo", String.class),
                f.get("origen_id", UUID.class),
                f.get("motivo", String.class),
                f.get("retirada", Boolean.class),
                f.get("rechazada_por", UUID.class),
                f.get("rechazada_en", OffsetDateTime.class),
                f.get("vence_en", OffsetDateTime.class),
                f.get("estado", String.class),
                f.get("tomada_por", UUID.class),
                f.get("tomada_en", OffsetDateTime.class),
                f.get("decision", String.class),
                f.get("nota", String.class),
                f.get("urgente", Boolean.class));
    }

    public record Tarea(
            UUID id,
            UUID reclamoId,
            String codigo,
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
            boolean urgente) {}

    /** El cursor: la ultima fila leida, en el orden de la lista. */
    public record Desde(boolean urgente, OffsetDateTime venceEn, UUID id) {}

    public record Cuentas(int tareasVencidas, int reclamosPorVencer) {}

    public record Limite(UUID reclamoId, OffsetDateTime limiteVigente, boolean abierto) {}
}
