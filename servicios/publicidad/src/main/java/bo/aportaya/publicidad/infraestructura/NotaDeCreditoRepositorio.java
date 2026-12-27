package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.NotaDeCredito;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code nota_credito_publicidad} y lo que se sabe de los cobros de {@code erp} sobre cada factura. */
@Component
public class NotaDeCreditoRepositorio {

    public Optional<Factura> factura(DSLContext dsl, UUID facturaId) {
        return dsl.resultQuery(
                        """
                        SELECT cuenta_publicitaria_id, monto_total, moneda, estado FROM publicidad.factura_publicidad WHERE id = ?::uuid
                        """,
                        facturaId)
                .fetchOptional(f -> new Factura(
                        f.get("cuenta_publicitaria_id", UUID.class),
                        f.get("monto_total", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("estado", String.class)));
    }

    public boolean tieneCobros(DSLContext dsl, UUID facturaId) {
        return !dsl.resultQuery(
                        """
                        SELECT 1 FROM publicidad.cobro_de_factura_publicidad WHERE factura_publicidad_id = ?::uuid AND cobrado_en IS NOT NULL LIMIT 1
                        """,
                        facturaId)
                .fetch()
                .isEmpty();
    }

    /** La nota pendiente o aprobada de la factura, si tiene una. */
    public Optional<UUID> vigenteDe(DSLContext dsl, UUID facturaId) {
        return dsl.resultQuery(
                        """
                        SELECT id FROM publicidad.nota_credito_publicidad WHERE factura_publicidad_id = ?::uuid AND estado <> 'RECHAZADA'
                        """,
                        facturaId)
                .fetchOptional(f -> f.get("id", UUID.class));
    }

    public void solicitar(DSLContext dsl, NotaDeCredito nota, OffsetDateTime ahora) {
        dsl.execute(
                """
                        INSERT INTO publicidad.nota_credito_publicidad (id, factura_publicidad_id, motivo, monto, moneda, estado, solicitada_por, solicitada_en) VALUES (?::uuid, ?::uuid, ?, ?, ?, 'PENDIENTE', ?::uuid, ?::timestamptz)
                        """,
                nota.id(),
                nota.facturaId(),
                nota.motivo(),
                nota.monto(),
                nota.moneda(),
                nota.solicitadaPor(),
                ahora);
    }

    public Optional<NotaDeCredito> nota(DSLContext dsl, UUID notaId) {
        return dsl.resultQuery(
                        """
                        SELECT id, factura_publicidad_id, motivo, monto, moneda, estado, solicitada_por FROM publicidad.nota_credito_publicidad WHERE id = ?::uuid
                        """,
                        notaId)
                .fetchOptional(f -> new NotaDeCredito(
                        f.get("id", UUID.class),
                        f.get("factura_publicidad_id", UUID.class),
                        f.get("motivo", String.class),
                        f.get("monto", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("estado", String.class),
                        f.get("solicitada_por", UUID.class)));
    }

    /** La precondicion va en la escritura: solo una resolucion gana. */
    public boolean resolver(DSLContext dsl, UUID notaId, String estado, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE publicidad.nota_credito_publicidad SET estado = ?, resuelta_por = ?::uuid, resuelta_en = ?::timestamptz WHERE id = ?::uuid AND estado = 'PENDIENTE'
                        """,
                        estado,
                        quien,
                        ahora,
                        notaId)
                == 1;
    }

    /** La cuenta por cobrar que erp abrio para la factura. Puede llegar despues de su primer cobro. */
    public void anotarCuenta(DSLContext dsl, UUID cuentaPorCobrarId, UUID facturaId) {
        dsl.execute(
                """
                        INSERT INTO publicidad.cobro_de_factura_publicidad (id, factura_publicidad_id) VALUES (?::uuid, ?::uuid) ON CONFLICT (id) DO UPDATE SET factura_publicidad_id = EXCLUDED.factura_publicidad_id
                        """,
                cuentaPorCobrarId,
                facturaId);
    }

    /** Un cobro de cualquier cuenta por cobrar: solo pesa si la cuenta resulta ser de una factura de publicidad. */
    public void anotarCobro(DSLContext dsl, UUID cuentaPorCobrarId, OffsetDateTime cuando) {
        dsl.execute(
                """
                        INSERT INTO publicidad.cobro_de_factura_publicidad (id, cobrado_en) VALUES (?::uuid, ?::timestamptz) ON CONFLICT (id) DO UPDATE SET cobrado_en = COALESCE(publicidad.cobro_de_factura_publicidad.cobrado_en, EXCLUDED.cobrado_en)
                        """,
                cuentaPorCobrarId,
                cuando);
    }

    public record Factura(UUID cuentaId, BigDecimal monto, String moneda, String estado) {}
}
