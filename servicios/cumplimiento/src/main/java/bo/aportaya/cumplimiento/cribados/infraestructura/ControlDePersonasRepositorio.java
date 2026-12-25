package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl.Conteo;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl.Estado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** {@code cumplimiento.control_de_personas}: una sola fila que dice si se criba a las personas y con que efecto (R-UIF-25). */
@Repository
public class ControlDePersonasRepositorio {

    /** Al arrancar. {@code encendido_desde} se renueva cada vez que pasa de apagado a encendido. */
    public void registrar(DSLContext dsl, boolean encendido, boolean exigido, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO cumplimiento.control_de_personas AS actual (encendido, exigido, modo, encendido_desde, actualizado_en)
                VALUES (?, ?, 'SOLO_CUENTA', CASE WHEN ? THEN ?::timestamptz END, ?::timestamptz)
                ON CONFLICT ((true)) DO UPDATE
                   SET encendido = EXCLUDED.encendido, exigido = EXCLUDED.exigido, actualizado_en = EXCLUDED.actualizado_en,
                       encendido_desde = CASE WHEN NOT EXCLUDED.encendido THEN NULL
                                              ELSE COALESCE(actual.encendido_desde, EXCLUDED.encendido_desde) END
                """,
                encendido,
                exigido,
                encendido,
                ahora,
                ahora);
    }

    public Optional<Estado> estado(DSLContext dsl) {
        return dsl.fetchOptional(
                        """
                        SELECT encendido, modo, encendido_desde, propuesto_por, propuesto_en FROM cumplimiento.control_de_personas
                        """)
                .map(f -> new Estado(
                        f.get("encendido", Boolean.class),
                        "APLICA".equals(f.get("modo", String.class)),
                        Optional.ofNullable(f.get("encendido_desde", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("propuesto_por", UUID.class)),
                        Optional.ofNullable(f.get("propuesto_en", OffsetDateTime.class))));
    }

    public boolean proponer(DSLContext dsl, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.control_de_personas SET propuesto_por = ?, propuesto_en = ?::timestamptz
                         WHERE encendido AND modo = 'SOLO_CUENTA' AND propuesto_por IS NULL
                        """,
                        quien,
                        ahora)
                == 1;
    }

    /** La precondicion va en la escritura: solo lo propuesto por otra persona. */
    public boolean aprobar(DSLContext dsl, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.control_de_personas SET modo = 'APLICA', aprobado_por = ?, aprobado_en = ?::timestamptz
                         WHERE encendido AND modo = 'SOLO_CUENTA' AND propuesto_por <> ?
                        """,
                        quien,
                        ahora,
                        quien)
                == 1;
    }

    public record SinFrenar(UUID cribadoId, UUID usuarioId) {}

    /** El ultimo cribado de cada persona, si es una coincidencia fuerte sin resolver que todavia no la freno. */
    public List<SinFrenar> sinFrenar(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        WITH ultimos AS (
                          SELECT DISTINCT ON (usuario_id) id, usuario_id, resultado, fuerza, documento_comparado
                            FROM cumplimiento.cribado_contraparte WHERE tipo_contraparte = 'PERSONA_NATURAL'
                           ORDER BY usuario_id, creado_en DESC, id)
                        SELECT u.id, u.usuario_id FROM ultimos u
                         WHERE u.resultado = 'COINCIDENCIA_POTENCIAL' AND u.fuerza = 'FUERTE'
                           AND NOT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas f WHERE f.origen_id = u.id)
                         ORDER BY u.usuario_id LIMIT ?
                        """,
                        limite)
                .map(f -> new SinFrenar(f.get("id", UUID.class), f.get("usuario_id", UUID.class)));
    }

    /** Con la fila tomada: si alguien la resuelve a la vez, uno de los dos espera al otro y no se frena lo ya descartado. */
    public boolean sigueSinResolver(DSLContext dsl, UUID cribadoId) {
        return dsl.fetchOptional(
                        """
                        SELECT 1 FROM cumplimiento.cribado_contraparte WHERE id = ? AND resultado = 'COINCIDENCIA_POTENCIAL' FOR UPDATE
                        """,
                        cribadoId)
                .isPresent();
    }

    public Conteo contar(DSLContext dsl) {
        var f = dsl.fetchOne(
                """
                WITH ultimos AS (
                  SELECT DISTINCT ON (usuario_id) id, usuario_id, resultado, fuerza, documento_comparado
                    FROM cumplimiento.cribado_contraparte WHERE tipo_contraparte = 'PERSONA_NATURAL'
                   ORDER BY usuario_id, creado_en DESC, id)
                 SELECT count(*)::int AS personas,
                        count(*) FILTER (WHERE u.resultado = 'COINCIDENCIA_POTENCIAL' AND u.fuerza = 'FUERTE')::int AS fuertes,
                        count(*) FILTER (WHERE u.resultado = 'COINCIDENCIA_POTENCIAL' AND u.fuerza <> 'FUERTE')::int AS a_revisar,
                        count(*) FILTER (WHERE NOT u.documento_comparado)::int AS sin_documento,
                        (SELECT count(*)::int FROM cumplimiento.persona_por_cribar WHERE cribada_en IS NULL) AS esperando,
                        (SELECT min(pedido_en) FROM cumplimiento.persona_por_cribar WHERE cribada_en IS NULL) AS esperando_desde,
                        COALESCE((SELECT r.terminado_en IS NOT NULL FROM cumplimiento.recorrido_de_lista r
                                   ORDER BY r.empezado_en DESC LIMIT 1), false) AS completo
                   FROM ultimos u
                """);
        return new Conteo(
                f.get("personas", Integer.class),
                f.get("fuertes", Integer.class),
                f.get("a_revisar", Integer.class),
                f.get("sin_documento", Integer.class),
                f.get("esperando", Integer.class),
                Optional.ofNullable(f.get("esperando_desde", OffsetDateTime.class)),
                f.get("completo", Boolean.class));
    }
}
