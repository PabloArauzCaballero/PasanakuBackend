package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** {@code anulacion_de_documento} y {@code resolucion_de_anulacion}: solo se agrega. Las reglas son R-CTB-18, en la base. */
public class AnulacionesRepositorio {

    public UUID pedir(DSLContext dsl, Pedido pedido, UUID solicitadaPor, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.anulacion_de_documento
                    (id, documento_tipo, documento_id, motivo, caso, numero_devolucion, solicitada_por, solicitada_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
                """,
                id,
                pedido.tipo(),
                pedido.documentoId(),
                pedido.motivo(),
                pedido.caso(),
                pedido.numeroDevolucion(),
                solicitadaPor,
                ahora);
        return id;
    }

    public Optional<UUID> pendienteDe(DSLContext dsl, String tipo, UUID documentoId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT a.id FROM erp.anulacion_de_documento a
                 WHERE a.documento_tipo = ? AND a.documento_id = ?
                   AND NOT EXISTS (SELECT 1 FROM erp.resolucion_de_anulacion r
                                    WHERE r.anulacion_de_documento_id = a.id)
                """,
                        tipo,
                        documentoId))
                .map(f -> f.get(0, UUID.class));
    }

    public void resolver(DSLContext dsl, UUID anulacionId, String resultado, UUID resueltaPor, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO erp.resolucion_de_anulacion
                    (id, anulacion_de_documento_id, resultado, resuelta_por, resuelta_en)
                VALUES (?, ?, ?, ?, ?::timestamptz)
                """,
                UUID.randomUUID(),
                anulacionId,
                resultado,
                resueltaPor,
                ahora);
    }

    /** El hecho que el documento ya informo al libro, si informo alguno: sin original no hay que revertir. */
    public Optional<String> hechoInformado(DSLContext dsl, UUID documentoId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                SELECT payload->>'hecho' FROM erp.evento_dominio
                 WHERE tipo = 'erp.hecho_contable' AND agregado_id = ? LIMIT 1
                """,
                        documentoId))
                .map(f -> f.get(0, String.class));
    }

    /** Las que esperan a otra persona, de la mas vieja a la mas nueva: es una cola. */
    public List<Pendiente> pendientes(
            DSLContext dsl, UUID sesion, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT a.id, a.documento_tipo, a.documento_id, a.motivo, a.caso, a.solicitada_en, d.numero,
                       d.monto, d.moneda, t.razon_social, a.solicitada_por = ? AS pedida_por_la_sesion
                  FROM erp.anulacion_de_documento a
                  JOIN LATERAL (
                       SELECT f.numero_factura AS numero, f.monto, f.moneda, f.tercero_comercial_id AS tercero_id
                         FROM erp.factura_proveedor f WHERE a.documento_tipo = 'FACTURA' AND f.id = a.documento_id
                       UNION ALL
                       SELECT f.numero_factura, p.monto, p.moneda, f.tercero_comercial_id
                         FROM erp.pago_a_proveedor p JOIN erp.factura_proveedor f ON f.id = p.factura_proveedor_id
                        WHERE a.documento_tipo = 'PAGO' AND p.id = a.documento_id
                       UNION ALL
                       SELECT NULL, c.monto, c.moneda, c.tercero_comercial_id
                         FROM erp.cuenta_por_cobrar c
                        WHERE a.documento_tipo = 'CUENTA_POR_COBRAR' AND c.id = a.documento_id) d ON true
                  LEFT JOIN erp.tercero_comercial t ON t.id = d.tercero_id
                 WHERE NOT EXISTS (SELECT 1 FROM erp.resolucion_de_anulacion r
                                    WHERE r.anulacion_de_documento_id = a.id)
                   AND (?::timestamptz IS NULL OR (a.solicitada_en, a.id) > (?::timestamptz, ?::uuid))
                 ORDER BY a.solicitada_en, a.id
                 LIMIT ?
                """,
                        sesion,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        limite)
                .map(f -> new Pendiente(
                        f.get("id", UUID.class),
                        f.get("documento_tipo", String.class),
                        f.get("documento_id", UUID.class),
                        f.get("numero", String.class),
                        f.get("razon_social", String.class),
                        f.get("monto", BigDecimal.class),
                        ListadosDeErpRepositorio.moneda(f),
                        f.get("motivo", String.class),
                        f.get("caso", String.class),
                        f.get("solicitada_en", OffsetDateTime.class),
                        f.get("pedida_por_la_sesion", Boolean.class)));
    }

    /** Los pagos de una factura, con su anulacion si la tienen. */
    public List<Pago> pagosDe(DSLContext dsl, UUID facturaId) {
        return dsl.fetch(
                        """
                SELECT p.id, p.monto, p.moneda, p.forma_pago, p.numero_comprobante, p.fecha_pago,
                       CASE WHEN erp.fn_ctb_anulado('PAGO', p.id) THEN 'ANULADO'
                            WHEN erp.fn_ctb_anulacion_pendiente('PAGO', p.id) THEN 'ANULACION_PENDIENTE'
                            ELSE 'VIGENTE' END AS estado,
                       COALESCE(l.asiento_contable_id, p.asiento_contable_id) AS asiento_contable_id,
                       erp.fn_ctb_anulacion_sin_asentar(p.id) AS anulacion_sin_asentar
                  FROM erp.pago_a_proveedor p
                  LEFT JOIN erp.enlace_asiento_documento l ON l.origen_tipo = 'PAGO_PROVEEDOR' AND l.origen_id = p.id
                       AND l.hecho = 'PAGO_REGISTRADO'
                 WHERE p.factura_proveedor_id = ?
                 ORDER BY p.fecha_pago DESC, p.id DESC LIMIT 200
                """,
                        facturaId)
                .map(f -> new Pago(
                        f.get("id", UUID.class),
                        f.get("monto", BigDecimal.class),
                        ListadosDeErpRepositorio.moneda(f),
                        f.get("forma_pago", String.class),
                        f.get("numero_comprobante", String.class),
                        f.get("fecha_pago", OffsetDateTime.class),
                        f.get("estado", String.class),
                        f.get("asiento_contable_id", UUID.class),
                        f.get("anulacion_sin_asentar", Boolean.class)));
    }

    public record Pedido(String tipo, UUID documentoId, String motivo, String caso, String numeroDevolucion) {}

    public record Pendiente(
            UUID id,
            String tipo,
            UUID documentoId,
            String numero,
            String razonSocial,
            BigDecimal monto,
            String moneda,
            String motivo,
            String caso,
            OffsetDateTime solicitadaEn,
            boolean pedidaPorLaSesion) {}

    public record Pago(
            UUID id,
            BigDecimal monto,
            String moneda,
            String formaPago,
            String numeroComprobante,
            OffsetDateTime fecha,
            String estado,
            UUID asientoContableId,
            boolean anulacionSinAsentar) {}
}
