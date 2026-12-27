package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** {@code nota_de_credito}: solo se agrega. Su identificador es el de la correccion que la pidio (R-CTB-59). */
@Repository
public class NotasDeCreditoRepositorio {

    public Optional<Nota> nota(DSLContext dsl, UUID ajusteId) {
        return dsl.resultQuery(
                        "SELECT cuenta_por_cobrar_id, monto, moneda FROM erp.nota_de_credito WHERE id = ?", ajusteId)
                .fetchOptional(f -> new Nota(
                        ajusteId,
                        f.get("cuenta_por_cobrar_id", UUID.class),
                        f.get("monto", BigDecimal.class),
                        f.get("moneda", String.class)));
    }

    public void emitir(DSLContext dsl, Nota nota, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO erp.nota_de_credito (id, cuenta_por_cobrar_id, monto, moneda, emitida_en)
                VALUES (?, ?, ?, ?, ?::timestamptz)
                """,
                nota.id(),
                nota.cuentaId(),
                nota.monto(),
                nota.moneda(),
                ahora);
    }

    public record Nota(UUID id, UUID cuentaId, BigDecimal monto, String moneda) {}
}
