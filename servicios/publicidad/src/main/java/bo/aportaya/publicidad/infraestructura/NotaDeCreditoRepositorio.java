package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.publicidad.dominio.FacturaCorregible;
import bo.aportaya.publicidad.dominio.NotaDeCredito;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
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
                        SELECT cuenta_publicitaria_id, monto_total, moneda, estado, factura_electronica_id FROM publicidad.factura_publicidad WHERE id = ?::uuid
                        """,
                        facturaId)
                .fetchOptional(f -> new Factura(
                        f.get("cuenta_publicitaria_id", UUID.class),
                        f.get("monto_total", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("estado", String.class),
                        f.get("factura_electronica_id", UUID.class) != null));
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

    /** Si erp ya aviso que cuenta por cobrar abrio para la factura: sin eso no se sabe si se cobro. */
    public boolean cuentaConocida(DSLContext dsl, UUID facturaId) {
        return !dsl.resultQuery(
                        """
                        SELECT 1 FROM publicidad.cobro_de_factura_publicidad WHERE factura_publicidad_id = ?::uuid LIMIT 1
                        """,
                        facturaId)
                .fetch()
                .isEmpty();
    }

    /** De la mas nueva a la mas vieja; {@code despuesDe} es la ultima factura de la pagina anterior, o nada. */
    public List<FacturaCorregible> facturas(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.resultQuery(
                        """
                        SELECT f.id, an.razon_social_facturacion, f.periodo, f.monto_total, f.moneda, f.generada_en,
                               (f.estado = 'COBRADA' OR EXISTS (SELECT 1 FROM publicidad.cobro_de_factura_publicidad c
                                  WHERE c.factura_publicidad_id = f.id AND c.cobrado_en IS NOT NULL)) AS con_cobros,
                               EXISTS (SELECT 1 FROM publicidad.cobro_de_factura_publicidad k
                                  WHERE k.factura_publicidad_id = f.id AND k.acreditada_en IS NOT NULL) AS acreditada,
                               n.id AS nota_id, n.motivo, n.estado AS nota_estado, n.solicitada_por
                          FROM publicidad.factura_publicidad f
                          JOIN publicidad.cuenta_publicitaria cta ON cta.id = f.cuenta_publicitaria_id
                          JOIN publicidad.anunciante an ON an.id = cta.anunciante_id
                          LEFT JOIN publicidad.nota_credito_publicidad n
                                 ON n.factura_publicidad_id = f.id AND n.estado <> 'RECHAZADA'
                         WHERE ?::uuid IS NULL OR (f.generada_en, f.id) <
                               (SELECT u.generada_en, u.id FROM publicidad.factura_publicidad u WHERE u.id = ?::uuid)
                         ORDER BY f.generada_en DESC, f.id DESC
                         LIMIT ?
                        """,
                        despuesDe,
                        despuesDe,
                        limite)
                .fetch(f -> new FacturaCorregible(
                        f.get("id", UUID.class),
                        f.get("razon_social_facturacion", String.class),
                        f.get("periodo", String.class),
                        f.get("monto_total", BigDecimal.class),
                        f.get("moneda", String.class),
                        f.get("generada_en", OffsetDateTime.class),
                        f.get("con_cobros", Boolean.class),
                        f.get("acreditada", Boolean.class),
                        f.get("nota_id", UUID.class) == null
                                ? null
                                : new NotaDeCredito(
                                        f.get("nota_id", UUID.class),
                                        f.get("id", UUID.class),
                                        f.get("motivo", String.class),
                                        f.get("monto_total", BigDecimal.class),
                                        f.get("moneda", String.class),
                                        f.get("nota_estado", String.class),
                                        f.get("solicitada_por", UUID.class))));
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

    /**
     * {@code erp} anulo el ultimo cobro. Si este aviso llegara despues de un cobro nuevo, la correccion igual se frena en
     * {@code erp} (la nota dejaria saldo a favor) y el consumo no se vuelve a facturar.
     */
    public void anotarSinCobros(DSLContext dsl, UUID cuentaPorCobrarId) {
        dsl.execute(
                "UPDATE publicidad.cobro_de_factura_publicidad SET cobrado_en = NULL WHERE id = ?::uuid",
                cuentaPorCobrarId);
    }

    /** {@code erp} confirma que la cuenta dejo de cobrar (nota o anulacion): desde aca el consumo se puede volver a facturar. */
    public void anotarNotaEmitida(DSLContext dsl, UUID cuentaPorCobrarId, UUID facturaId, OffsetDateTime cuando) {
        dsl.execute(
                """
                        INSERT INTO publicidad.cobro_de_factura_publicidad (id, factura_publicidad_id, acreditada_en) VALUES (?::uuid, ?::uuid, ?::timestamptz) ON CONFLICT (id) DO UPDATE SET factura_publicidad_id = EXCLUDED.factura_publicidad_id, acreditada_en = COALESCE(publicidad.cobro_de_factura_publicidad.acreditada_en, EXCLUDED.acreditada_en)
                        """,
                cuentaPorCobrarId,
                facturaId,
                cuando);
    }

    /** Correcciones aprobadas antes de {@code antesDe} que {@code erp} todavia no confirmo: su consumo no se factura. */
    public List<UUID> sinConfirmar(DSLContext dsl, OffsetDateTime antesDe) {
        return dsl.resultQuery(
                        """
                        SELECT n.id FROM publicidad.nota_credito_publicidad n
                         WHERE n.estado = 'APROBADA' AND n.resuelta_en < ?::timestamptz
                           AND NOT EXISTS (SELECT 1 FROM publicidad.cobro_de_factura_publicidad k
                                  WHERE k.factura_publicidad_id = n.factura_publicidad_id AND k.acreditada_en IS NOT NULL)
                         ORDER BY n.resuelta_en
                        """,
                        antesDe)
                .fetch(f -> f.get("id", UUID.class));
    }

    public record Factura(
            UUID cuentaId, BigDecimal monto, String moneda, String estado, boolean conComprobanteFiscal) {}
}
