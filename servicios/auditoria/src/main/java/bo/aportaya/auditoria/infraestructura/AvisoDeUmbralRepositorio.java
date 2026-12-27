package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.Pagina;
import bo.aportaya.auditoria.dominio.Umbral;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code auditoria.aviso_de_umbral} y {@code auditoria.aviso_emitido}. */
@Component
public class AvisoDeUmbralRepositorio {

    private static final String COLUMNAS =
            """
            SELECT a.id, a.persona_id, a.codigo, a.unidad, a.sentido, a.umbral, a.activo, e.dia, e.periodo
              FROM auditoria.aviso_de_umbral a
              LEFT JOIN LATERAL (SELECT x.dia, x.periodo FROM auditoria.aviso_emitido x
                                  WHERE x.aviso_de_umbral_id = a.id ORDER BY x.dia DESC LIMIT 1) e ON true
            """;

    /** Uno por persona e indicador: volver a guardarlo lo reemplaza. */
    public void guardar(
            DSLContext dsl,
            UUID persona,
            String codigo,
            String unidad,
            Umbral.Sentido sentido,
            BigDecimal valor,
            boolean activo) {
        dsl.execute(
                """
                INSERT INTO auditoria.aviso_de_umbral (persona_id, codigo, unidad, sentido, umbral, activo)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (codigo, persona_id) DO UPDATE
                   SET unidad = EXCLUDED.unidad, sentido = EXCLUDED.sentido, umbral = EXCLUDED.umbral,
                       activo = EXCLUDED.activo
                """,
                persona,
                codigo,
                unidad,
                sentido.name(),
                valor,
                activo);
    }

    public Optional<Umbral> de(DSLContext dsl, UUID persona, String codigo) {
        return dsl.fetch(COLUMNAS + " WHERE a.persona_id = ? AND a.codigo = ?", persona, codigo).stream()
                .findFirst()
                .map(AvisoDeUmbralRepositorio::aUmbral);
    }

    public Pagina<Umbral> deLaPersona(
            DSLContext dsl, UUID persona, Collection<String> codigos, int pagina, int limite) {
        String[] visibles = codigos.toArray(String[]::new);
        int total = dsl.fetchOne(
                        "SELECT count(*) FROM auditoria.aviso_de_umbral WHERE persona_id = ? AND codigo = ANY(?)",
                        persona,
                        visibles)
                .get(0, Integer.class);
        List<Umbral> avisos = dsl.fetch(
                        COLUMNAS + " WHERE a.persona_id = ? AND a.codigo = ANY(?) ORDER BY a.codigo LIMIT ? OFFSET ?",
                        persona,
                        visibles,
                        limite,
                        (pagina - 1) * limite)
                .map(AvisoDeUmbralRepositorio::aUmbral);
        return new Pagina<>(avisos, total);
    }

    public List<Umbral> activosDe(DSLContext dsl, String codigo) {
        return dsl.fetch(COLUMNAS + " WHERE a.codigo = ? AND a.activo ORDER BY a.persona_id", codigo)
                .map(AvisoDeUmbralRepositorio::aUmbral);
    }

    /**
     * Deja el aviso de ese dia. No sale otro el mismo dia (lo garantiza la unicidad), ni se repite por el mismo valor del
     * mismo periodo al dia siguiente.
     */
    public boolean emitir(DSLContext dsl, UUID avisoId, LocalDate dia, String periodo, BigDecimal valor) {
        return dsl.execute(
                        """
                        INSERT INTO auditoria.aviso_emitido (aviso_de_umbral_id, dia, periodo, valor)
                        SELECT ?, CAST(? AS date), ?, CAST(? AS numeric)
                         WHERE NOT EXISTS (SELECT 1 FROM auditoria.aviso_emitido
                                            WHERE aviso_de_umbral_id = ? AND periodo = ? AND valor = CAST(? AS numeric))
                        ON CONFLICT (dia, aviso_de_umbral_id) DO NOTHING
                        """,
                        avisoId,
                        dia,
                        periodo,
                        valor,
                        avisoId,
                        periodo,
                        valor)
                == 1;
    }

    /** El nombre con que su dueño publico el indicador por ultima vez. */
    public Optional<String> nombreDe(DSLContext dsl, String codigo) {
        return dsl
                .fetch(
                        "SELECT nombre FROM auditoria.indicador_kpi WHERE codigo = ? ORDER BY calculado_en DESC LIMIT 1",
                        codigo)
                .stream()
                .findFirst()
                .map(r -> r.get(0, String.class));
    }

    private static Umbral aUmbral(Record r) {
        return new Umbral(
                r.get("id", UUID.class),
                r.get("persona_id", UUID.class),
                r.get("codigo", String.class),
                r.get("unidad", String.class),
                Umbral.Sentido.valueOf(r.get("sentido", String.class)),
                r.get("umbral", BigDecimal.class),
                r.get("activo", Boolean.class),
                Optional.ofNullable(r.get("dia", LocalDate.class))
                        .map(dia -> new Umbral.Emitido(dia, r.get("periodo", String.class))));
    }
}
