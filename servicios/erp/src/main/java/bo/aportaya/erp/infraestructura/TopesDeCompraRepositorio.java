package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** {@code tope_de_compra} y {@code resolucion_de_tope}: solo se agrega. Las reglas son R-CTB-56, en la base. */
@Repository
public class TopesDeCompraRepositorio {

    /** El que rige hoy; vacio si no hay ninguno y no se pide otra firma. */
    public Optional<BigDecimal> vigente(DSLContext dsl, String moneda) {
        return Optional.ofNullable(
                dsl.fetchOne("SELECT erp.fn_ctb_tope_vigente(?, (now() AT TIME ZONE 'America/La_Paz')::date)", moneda)
                        .get(0, BigDecimal.class));
    }

    /** Los ultimos, del mas nuevo al mas viejo, con lo que les paso. */
    public List<Tope> ultimos(DSLContext dsl, UUID sesion, String moneda) {
        return dsl.fetch(
                        """
                SELECT t.id, t.monto, t.vigente_desde, t.provisorio, t.motivo, t.propuesto_en,
                       COALESCE(t.propuesto_por = ?, false) AS propuesto_por_la_sesion,
                       t.cancela_a,
                       CASE WHEN t.provisorio THEN 'PROVISORIO' WHEN r.resultado IS NULL THEN 'PENDIENTE'
                            WHEN r.resultado = 'DESCARTADO' THEN 'DESCARTADO'
                            WHEN erp.fn_ctb_tope_cancelado(t.id) THEN 'CANCELADO'
                            WHEN t.vigente_desde > (now() AT TIME ZONE 'America/La_Paz')::date THEN 'PROGRAMADO'
                            ELSE 'CONFIRMADO' END AS estado
                  FROM erp.tope_de_compra t LEFT JOIN erp.resolucion_de_tope r ON r.tope_de_compra_id = t.id
                 WHERE t.moneda = ?
                 ORDER BY t.propuesto_en DESC, t.id DESC LIMIT 20
                """,
                        sesion,
                        moneda)
                .map(f -> new Tope(
                        f.get("id", UUID.class),
                        f.get("monto", BigDecimal.class),
                        f.get("vigente_desde", LocalDate.class),
                        f.get("estado", String.class),
                        f.get("motivo", String.class),
                        f.get("propuesto_en", OffsetDateTime.class),
                        f.get("propuesto_por_la_sesion", Boolean.class),
                        Optional.ofNullable(f.get("cancela_a", UUID.class))));
    }

    public UUID proponer(
            DSLContext dsl,
            BigDecimal monto,
            String moneda,
            LocalDate desde,
            String motivo,
            Optional<UUID> cancelaA,
            UUID propuestoPor,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.tope_de_compra (id, monto, moneda, vigente_desde, motivo, cancela_a, propuesto_por, propuesto_en)
                VALUES (?, ?, ?, ?, ?, ?::uuid, ?, ?::timestamptz)
                """,
                id,
                monto,
                moneda,
                desde,
                motivo,
                cancelaA.orElse(null),
                propuestoPor,
                ahora);
        return id;
    }

    /** Falso si no existe o ya se respondio. */
    public boolean resolver(DSLContext dsl, UUID topeId, String resultado, UUID resueltoPor, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO erp.resolucion_de_tope (id, tope_de_compra_id, resultado, resuelto_por, resuelto_en)
                        SELECT ?, t.id, ?, ?, ?::timestamptz FROM erp.tope_de_compra t WHERE t.id = ?
                        ON CONFLICT (tope_de_compra_id) DO NOTHING
                        """,
                        UUID.randomUUID(),
                        resultado,
                        resueltoPor,
                        ahora,
                        topeId)
                == 1;
    }

    public record Tope(
            UUID id,
            BigDecimal monto,
            LocalDate vigenteDesde,
            String estado,
            String motivo,
            OffsetDateTime propuestoEn,
            boolean propuestoPorLaSesion,
            Optional<UUID> cancelaA) {}
}
