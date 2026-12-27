package bo.aportaya.erp.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lectura de un {@code estado_financiero_generado} ya sellado (append-only): solo lectura. */
@Component
public class EstadosFinancierosRepositorio {

    public Optional<Guardado> guardado(DSLContext dsl, UUID estadoFinancieroId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT id, tipo, generado_en, cast(datos AS text) AS datos, hash_contenido
                  FROM erp.estado_financiero_generado WHERE id = ?
                """,
                        estadoFinancieroId))
                .map(f -> new Guardado(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("generado_en", OffsetDateTime.class),
                        f.get("datos", String.class),
                        f.get("hash_contenido", String.class)));
    }

    /**
     * Los generados, del mas nuevo al mas viejo. Provisorio: se genero antes de que el mes cerrara, y no reemplaza al
     * posterior al cierre (CU-106, 2a). Lo dice el documento; los de antes de sellarlo, la fecha del cierre.
     */
    public List<Generado> generados(DSLContext dsl, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT g.id, g.tipo, g.generado_en, g.hash_contenido, j.anio, p.mes,
                       COALESCE(g.datos ->> 'situacion' = 'PROVISORIO',
                                NOT EXISTS (SELECT 1 FROM erp.cierre_periodo_contable c
                                             WHERE c.periodo_contable_id = p.id AND c.cerrado_en <= g.generado_en)) AS provisorio
                  FROM erp.estado_financiero_generado g
                  JOIN erp.periodo_contable p ON p.id = g.periodo_contable_id
                  JOIN erp.ejercicio_fiscal j ON j.id = p.ejercicio_fiscal_id
                 WHERE ?::timestamptz IS NULL OR (g.generado_en, g.id) < (?::timestamptz, ?::uuid)
                 ORDER BY g.generado_en DESC, g.id DESC LIMIT ?
                """,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(f -> new Generado(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("anio", Integer.class),
                        f.get("mes", Integer.class),
                        f.get("generado_en", OffsetDateTime.class),
                        f.get("hash_contenido", String.class),
                        f.get("provisorio", Boolean.class)));
    }

    public record Generado(
            UUID id,
            String tipo,
            int anio,
            int mes,
            OffsetDateTime generadoEn,
            String hashContenido,
            boolean provisorio) {}

    /** {@code datos} como lo devuelve JSONB: normalizado, por eso NO es el texto que se hasheo. */
    public record Guardado(UUID id, String tipo, OffsetDateTime generadoEn, String datos, String hashContenido) {}
}
