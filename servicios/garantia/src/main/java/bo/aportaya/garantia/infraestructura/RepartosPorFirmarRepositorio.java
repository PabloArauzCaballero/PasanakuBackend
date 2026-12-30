package bo.aportaya.garantia.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** R-GAR-33 · el reparto de recargos que espera sus dos firmas. Uno por fondo. */
public final class RepartosPorFirmarRepositorio {

    public record Reparto(UUID fondoId, UUID grupoId, BigDecimal monto, UUID preparadoPor, UUID autorizadoPor) {}

    /** Lo anota el sistema. Si el importe cambio, las firmas viejas dejan de valer. */
    public void anotar(
            DSLContext dsl, UUID fondoId, UUID grupoId, BigDecimal monto, String moneda, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.reparto_de_recargos AS r (fondo_id, grupo_id, monto, moneda, anotado_en)
                VALUES (?, ?, ?, ?, ?::timestamptz)
                ON CONFLICT (fondo_id) DO UPDATE SET monto = excluded.monto, anotado_en = excluded.anotado_en,
                       preparado_por = NULL, preparado_en = NULL, autorizado_por = NULL, autorizado_en = NULL
                 WHERE r.monto <> excluded.monto
                """,
                fondoId,
                grupoId,
                monto,
                moneda,
                ahora);
    }

    public boolean autorizado(DSLContext dsl, UUID fondoId, BigDecimal monto) {
        return dsl.fetchOptional(
                        """
                        SELECT 1 FROM garantia.reparto_de_recargos
                         WHERE fondo_id = ? AND autorizado_por IS NOT NULL AND monto = ?""",
                        fondoId,
                        monto)
                .isPresent();
    }

    /** Con la fila tomada: dos firmas a la vez van una detras de la otra. */
    public Optional<Reparto> delGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.fetchOptional(
                        """
                        SELECT fondo_id, grupo_id, monto, preparado_por, autorizado_por
                          FROM garantia.reparto_de_recargos WHERE grupo_id = ? FOR UPDATE""",
                        grupoId)
                .map(f -> new Reparto(
                        f.get("fondo_id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        f.get("monto", BigDecimal.class),
                        f.get("preparado_por", UUID.class),
                        f.get("autorizado_por", UUID.class)));
    }

    public void preparar(DSLContext dsl, UUID fondoId, UUID persona, OffsetDateTime ahora) {
        dsl.execute(
                """
                        UPDATE garantia.reparto_de_recargos SET preparado_por = ?, preparado_en = ?::timestamptz
                         WHERE fondo_id = ? AND preparado_por IS NULL""",
                persona,
                ahora,
                fondoId);
    }

    public void autorizar(DSLContext dsl, UUID fondoId, UUID persona, OffsetDateTime ahora) {
        dsl.execute(
                """
                        UPDATE garantia.reparto_de_recargos SET autorizado_por = ?, autorizado_en = ?::timestamptz
                         WHERE fondo_id = ? AND autorizado_por IS NULL""",
                persona,
                ahora,
                fondoId);
    }
}
