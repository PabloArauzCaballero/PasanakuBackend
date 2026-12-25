package bo.aportaya.erp.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Los documentos de compra que no dicen quien los cargo y quien los reconfirma (R-CTB-15). El autor de un documento, el
 * que consta o el que lo reconfirmo, lo resuelve {@code erp.fn_ctb_autor}: es la misma cuenta que hace la base.
 */
public class AutoresRepositorio {

    /** Proveedores que no son solo clientes, ordenes sin cancelar, facturas y cuentas por cobrar con saldo y presupuestos en
     * borrador: lo demas ya no espera a nadie. */
    public List<DocumentoSinAutor> pendientes(DSLContext dsl, String despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT d.tipo, d.id, d.referencia, coalesce(t.razon_social, d.de) AS razon_social
                  FROM (SELECT 'PROVEEDOR' AS tipo, p.id, NULL::varchar AS referencia, p.id AS tercero_id, NULL::varchar AS de
                          FROM erp.tercero_comercial p WHERE p.creado_por IS NULL AND p.tipo <> 'CLIENTE'
                        UNION ALL
                        SELECT 'ORDEN', o.id, o.numero, o.tercero_comercial_id, NULL
                          FROM erp.orden_compra o WHERE o.creada_por IS NULL AND o.estado <> 'CANCELADA'
                        UNION ALL
                        SELECT 'FACTURA', f.id, f.numero_factura, f.tercero_comercial_id, NULL
                          FROM erp.factura_proveedor f
                         WHERE f.registrada_por IS NULL AND f.estado <> 'ANULADA'
                           AND NOT erp.fn_ctb_anulado('FACTURA', f.id)
                           AND f.monto > (SELECT coalesce(sum(g.monto), 0) FROM erp.pago_a_proveedor g
                                           WHERE g.factura_proveedor_id = f.id AND NOT erp.fn_ctb_anulado('PAGO', g.id))
                        UNION ALL
                        SELECT 'PRESUPUESTO', b.id, b.nombre, NULL, cc.nombre
                          FROM erp.presupuesto b JOIN erp.centro_costo cc ON cc.id = b.centro_costo_id
                         WHERE b.creado_por IS NULL AND b.estado = 'BORRADOR'
                        UNION ALL
                        SELECT 'CUENTA_POR_COBRAR', c.id, NULL, c.tercero_comercial_id, 'Sin cliente registrado'
                          FROM erp.cuenta_por_cobrar c
                         WHERE c.abierta_por IS NULL AND c.estado <> 'INCOBRABLE'
                           AND NOT erp.fn_ctb_anulado('CUENTA_POR_COBRAR', c.id)
                           AND c.monto > (SELECT coalesce(sum(h.monto), 0) FROM erp.cobro_cuenta_por_cobrar h
                                           WHERE h.cuenta_por_cobrar_id = c.id AND NOT erp.fn_ctb_anulado('COBRO', h.id))) d
                  LEFT JOIN erp.tercero_comercial t ON t.id = d.tercero_id
                 WHERE NOT EXISTS (SELECT 1 FROM erp.reconfirmacion_de_autor r
                                    WHERE r.documento_tipo = d.tipo AND r.documento_id = d.id)
                   AND (?::varchar IS NULL OR (d.tipo, d.id) > (?::varchar, ?::uuid))
                 ORDER BY d.tipo, d.id
                 LIMIT ?
                """,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        limite)
                .map(f -> new DocumentoSinAutor(
                        f.get("tipo", String.class),
                        f.get("id", UUID.class),
                        f.get("referencia", String.class),
                        f.get("razon_social", String.class)));
    }

    public boolean yaLaReconfirmo(DSLContext dsl, String tipo, UUID documentoId, UUID persona) {
        return dsl.fetchOne(
                        """
                SELECT 1 FROM erp.reconfirmacion_de_autor
                 WHERE documento_tipo = ? AND documento_id = ? AND reconfirmada_por = ?
                """,
                        tipo,
                        documentoId,
                        persona)
                != null;
    }

    public void reconfirmar(
            DSLContext dsl, String tipo, UUID documentoId, UUID persona, String motivo, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO erp.reconfirmacion_de_autor
                    (id, documento_tipo, documento_id, reconfirmada_por, reconfirmada_en, motivo)
                VALUES (?, ?, ?, ?, ?::timestamptz, ?)
                """,
                UUID.randomUUID(),
                tipo,
                documentoId,
                persona,
                ahora,
                motivo);
    }

    public record DocumentoSinAutor(String tipo, UUID id, String referencia, String razonSocial) {}
}
