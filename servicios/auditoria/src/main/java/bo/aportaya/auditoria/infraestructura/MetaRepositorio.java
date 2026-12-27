package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.Meta;
import bo.aportaya.auditoria.dominio.Pagina;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code auditoria.meta_de_indicador}. */
@Component
public class MetaRepositorio {

    /** La meta aprobada de la fila {@code k} de {@code indicador_kpi} que se esta leyendo. Solo hay metas globales. */
    static final Field<BigDecimal> APROBADA = DSL.field(
            "(SELECT m.valor FROM auditoria.meta_de_indicador m WHERE m.codigo = k.codigo AND m.unidad = k.unidad"
                    + " AND m.periodo = k.periodo AND m.estado = 'APROBADA' AND k.dimension = 'GLOBAL')",
            BigDecimal.class);

    /** La aprobada; sin ella, lo que traiga la fila. */
    static final Field<BigDecimal> VIGENTE = DSL.coalesce(APROBADA, DSL.field("k.meta", BigDecimal.class));

    private static final String COLUMNAS =
            """
                SELECT id, codigo, unidad, periodo, valor, estado, propuesta_por, propuesta_en, aprobada_por,
                aprobada_en, version FROM auditoria.meta_de_indicador""";

    /** De a uno por meta: entre mirar si existe y guardarla no se mete otra propuesta. */
    public void deAUno(DSLContext dsl, String codigo, String unidad, String periodo) {
        dsl.fetch(
                "SELECT pg_advisory_xact_lock(hashtextextended('meta:' || ?::text, 0))",
                codigo + ":" + unidad + ":" + periodo);
    }

    public Optional<Meta> de(DSLContext dsl, String codigo, String unidad, String periodo) {
        return dsl
                .fetch(COLUMNAS + " WHERE codigo = ? AND unidad = ? AND periodo = ?", codigo, unidad, periodo)
                .stream()
                .findFirst()
                .map(MetaRepositorio::aMeta);
    }

    public Optional<Meta> porId(DSLContext dsl, UUID id) {
        return dsl.fetch(COLUMNAS + " WHERE id = ?", id).stream().findFirst().map(MetaRepositorio::aMeta);
    }

    public UUID crear(
            DSLContext dsl,
            String codigo,
            String unidad,
            String periodo,
            BigDecimal valor,
            UUID quien,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO auditoria.meta_de_indicador
                       (id, codigo, unidad, periodo, valor, estado, propuesta_por, propuesta_en, version)
                VALUES (?, ?, ?, ?, ?, 'PROPUESTA', ?, CAST(? AS timestamptz), 1)
                """,
                id,
                codigo,
                unidad,
                periodo,
                valor,
                quien,
                ahora);
        return id;
    }

    /** Cambia una propuesta todavia sin aprobar. */
    public void reproponer(DSLContext dsl, UUID id, BigDecimal valor, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE auditoria.meta_de_indicador
                   SET valor = ?, propuesta_por = ?, propuesta_en = CAST(? AS timestamptz), version = version + 1
                 WHERE id = ? AND estado = 'PROPUESTA'
                """,
                valor,
                quien,
                ahora,
                id);
    }

    /** La precondicion va en la escritura: sin aprobar, la version leida y aprobada por otra persona. */
    public boolean aprobar(DSLContext dsl, UUID id, int version, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE auditoria.meta_de_indicador
                           SET estado = 'APROBADA', aprobada_por = ?, aprobada_en = CAST(? AS timestamptz),
                               version = version + 1
                         WHERE id = ? AND version = ? AND estado = 'PROPUESTA' AND propuesta_por <> ?
                        """,
                        quien,
                        ahora,
                        id,
                        version,
                        quien)
                == 1;
    }

    /** Del periodo mas nuevo al mas viejo, con desempate estable. */
    public Pagina<Meta> listar(DSLContext dsl, Collection<String> codigos, int pagina, int limite) {
        String[] suyos = codigos.toArray(String[]::new);
        int total = dsl.fetchOne(
                        "SELECT count(*) FROM auditoria.meta_de_indicador WHERE codigo = ANY(?)", (Object) suyos)
                .get(0, Integer.class);
        List<Meta> metas = dsl.fetch(
                        COLUMNAS + " WHERE codigo = ANY(?) ORDER BY periodo DESC, codigo, unidad LIMIT ? OFFSET ?",
                        suyos,
                        limite,
                        (pagina - 1) * limite)
                .map(MetaRepositorio::aMeta);
        return new Pagina<>(metas, total);
    }

    private static Meta aMeta(Record r) {
        return new Meta(
                r.get("id", UUID.class),
                r.get("codigo", String.class),
                r.get("unidad", String.class),
                r.get("periodo", String.class),
                r.get("valor", BigDecimal.class),
                "APROBADA".equals(r.get("estado", String.class)),
                r.get("propuesta_por", UUID.class),
                r.get("propuesta_en", OffsetDateTime.class),
                r.get("aprobada_por", UUID.class),
                r.get("aprobada_en", OffsetDateTime.class),
                r.get("version", Integer.class));
    }
}
