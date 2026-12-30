package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Las rendiciones de gastos. Append-only: se rinde y despues otra persona resuelve (R-CTB-63). */
@Component
public class RendicionesRepositorio {

    public UUID rendir(DSLContext dsl, String motivo, String moneda, List<Gasto> gastos, UUID quien) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO erp.rendicion_de_gastos (id, rendida_por, motivo, moneda) VALUES (?::uuid, ?::uuid, ?, ?)",
                id,
                quien,
                motivo,
                moneda);
        gastos.forEach(g -> dsl.execute(
                """
                INSERT INTO erp.gasto_de_rendicion
                    (rendicion_de_gastos_id, fecha, descripcion, numero_comprobante, monto, moneda)
                VALUES (?::uuid, ?::date, ?, ?, ?, ?)
                """,
                id,
                g.fecha(),
                g.descripcion(),
                g.numeroComprobante(),
                g.monto(),
                moneda));
        return id;
    }

    public void resolver(DSLContext dsl, UUID id, String resultado, String motivo, UUID quien, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO erp.resolucion_de_rendicion
                    (rendicion_de_gastos_id, resultado, motivo, resuelta_por, resuelta_en)
                VALUES (?::uuid, ?, ?, ?::uuid, ?::timestamptz)
                """,
                id,
                resultado,
                motivo,
                quien,
                ahora);
    }

    /** Las ultimas cien, las que esperan respuesta primero. */
    public List<Rendicion> ultimas(DSLContext dsl, UUID sesion) {
        Map<UUID, Rendicion> porId = new LinkedHashMap<>();
        dsl.fetch(
                        """
                WITH r AS (
                  SELECT a.id, a.motivo, a.moneda, a.registrada_en, a.rendida_por = ?::uuid AS propia,
                         COALESCE(x.resultado, 'PENDIENTE') AS estado, x.motivo AS respuesta
                    FROM erp.rendicion_de_gastos a
                    LEFT JOIN erp.resolucion_de_rendicion x ON x.rendicion_de_gastos_id = a.id
                   ORDER BY (x.id IS NOT NULL), a.registrada_en DESC, a.id
                   LIMIT 100)
                SELECT r.*, g.fecha, g.descripcion, g.numero_comprobante, g.monto
                  FROM r JOIN erp.gasto_de_rendicion g ON g.rendicion_de_gastos_id = r.id
                 ORDER BY (r.estado <> 'PENDIENTE'), r.registrada_en DESC, r.id, g.fecha, g.id
                """,
                        sesion)
                .forEach(f -> porId.computeIfAbsent(
                                f.get("id", UUID.class),
                                id -> new Rendicion(
                                        id,
                                        f.get("motivo", String.class),
                                        f.get("moneda", String.class).strip(),
                                        f.get("registrada_en", OffsetDateTime.class),
                                        f.get("propia", Boolean.class),
                                        f.get("estado", String.class),
                                        f.get("respuesta", String.class),
                                        new ArrayList<>()))
                        .gastos()
                        .add(new Gasto(
                                f.get("fecha", LocalDate.class),
                                f.get("descripcion", String.class),
                                f.get("numero_comprobante", String.class),
                                f.get("monto", BigDecimal.class))));
        return List.copyOf(porId.values());
    }

    public record Gasto(LocalDate fecha, String descripcion, String numeroComprobante, BigDecimal monto) {}

    public record Rendicion(
            UUID id,
            String motivo,
            String moneda,
            OffsetDateTime registradaEn,
            boolean propia,
            String estado,
            String respuesta,
            List<Gasto> gastos) {

        public BigDecimal total() {
            return gastos.stream().map(Gasto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }
}
