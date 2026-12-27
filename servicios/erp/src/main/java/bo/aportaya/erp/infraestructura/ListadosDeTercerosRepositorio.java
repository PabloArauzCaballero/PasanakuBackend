package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Las lecturas de listado del backoffice (carril A · A6) que giran alrededor de un tercero comercial:
 * ordenes de compra, facturas de proveedor y cuentas por cobrar. Solo lectura y solo del esquema
 * {@code erp}. Mismas reglas que {@link ListadosDeErpRepositorio}: texto fijo y keyset descendente.
 */
@Component
public class ListadosDeTercerosRepositorio {

    public List<Orden> ordenes(
            DSLContext dsl, UUID sesion, List<String> estados, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT o.id, o.numero, o.tercero_comercial_id, t.razon_social, o.centro_costo_id,
                       cc.nombre AS centro_nombre, o.estado, o.monto_total, o.moneda, o.creada_en,
                       COALESCE(erp.fn_ctb_autor('ORDEN', o.id) = ?, false) AS creada_por_la_sesion,
                       GREATEST(0, o.monto_total - (SELECT COALESCE(sum(f.monto), 0) FROM erp.factura_proveedor f
                                         WHERE f.orden_compra_id = o.id AND f.estado <> 'ANULADA'
                                           AND NOT erp.fn_ctb_anulado('FACTURA', f.id))) AS por_facturar
                  FROM erp.orden_compra o
                  JOIN erp.tercero_comercial t ON t.id = o.tercero_comercial_id
                  LEFT JOIN erp.centro_costo cc ON cc.id = o.centro_costo_id
                 WHERE o.estado = ANY (?::varchar[])
                   AND (?::timestamptz IS NULL OR (o.creada_en, o.id) < (?::timestamptz, ?::uuid))
                 ORDER BY o.creada_en DESC, o.id DESC
                 LIMIT ?
                """,
                        sesion,
                        ListadosDeErpRepositorio.arreglo(estados),
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(f -> new Orden(
                        f.get("id", UUID.class),
                        f.get("numero", String.class),
                        f.get("tercero_comercial_id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("centro_costo_id", UUID.class),
                        f.get("centro_nombre", String.class),
                        f.get("estado", String.class),
                        f.get("monto_total", BigDecimal.class),
                        ListadosDeErpRepositorio.moneda(f),
                        f.get("creada_en", OffsetDateTime.class),
                        f.get("por_facturar", BigDecimal.class),
                        f.get("creada_por_la_sesion", Boolean.class)));
    }

    /**
     * A quienes se les compra. {@code buscar} va contra la razon social, sin acentos ni mayusculas y con los comodines
     * escapados. Del documento salen solo sus ultimos tres caracteres: alcanzan para distinguir dos nombres iguales.
     */
    public List<Proveedor> proveedores(
            DSLContext dsl, String buscar, List<String> estados, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT t.id, t.razon_social, t.estado, t.creado_en,
                       CASE WHEN length(t.numero_documento) >= 6 THEN right(t.numero_documento, 3) END AS documento_final,
                       erp.fn_ctb_autor('PROVEEDOR', t.id) IS NULL AS sin_autor
                  FROM erp.tercero_comercial t
                 WHERE t.tipo IN ('PROVEEDOR', 'AMBOS')
                   AND t.estado = ANY (?::varchar[])
                   AND (?::text IS NULL OR erp.fn_ctb_buscable(t.razon_social)
                        LIKE '%' || regexp_replace(erp.fn_ctb_buscable(?::text), '([\\\\%_])', '\\\\\\1', 'g') || '%')
                   AND (?::timestamptz IS NULL OR (t.creado_en, t.id) < (?::timestamptz, ?::uuid))
                 ORDER BY t.creado_en DESC, t.id DESC
                 LIMIT ?
                """,
                        ListadosDeErpRepositorio.arreglo(estados), buscar, buscar, antesDe, antesDe, antesDeId, limite)
                .map(f -> new Proveedor(
                        f.get("id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("documento_final", String.class),
                        f.get("estado", String.class),
                        f.get("sin_autor", Boolean.class),
                        f.get("creado_en", OffsetDateTime.class)));
    }

    /**
     * {@code aprobada_por_la_sesion} se resuelve contra el sujeto del token, nunca en el cliente (R-CTB-05).
     *
     * <p>Lo pagado, el saldo y el estado se DERIVAN de {@code pago_a_proveedor}, igual que en CU-103: la
     * factura es append-only, asi que {@code monto_pagado} y {@code estado} se quedan como se insertaron y
     * {@code saldo_pendiente} no es una columna generada en el DDL. Leerlos tal cual mentiria.
     */
    public List<Factura> facturas(
            DSLContext dsl, UUID sesion, List<String> estados, LocalDate antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT f.id, f.numero_factura, f.tercero_comercial_id, t.razon_social, f.orden_compra_id,
                       f.fecha_emision, f.fecha_vencimiento, e.estado, f.monto, x.pagado AS monto_pagado,
                       f.monto - x.pagado AS saldo_pendiente, f.moneda,
                       COALESCE(l.asiento_contable_id, f.asiento_contable_id) AS asiento_contable_id,
                       COALESCE(s.id IN (COALESCE(a.aprobada_por, f.aprobada_por), z.aprobada_por), false) AS aprobada_por_la_sesion,
                       COALESCE(s.id IN (q.cargo, q.alta), false) AS cargada_por_la_sesion,
                       COALESCE(s.id = q.pidio, false) AS pedida_por_la_sesion,
                       q.cargo IS NULL OR q.alta IS NULL OR (f.orden_compra_id IS NOT NULL AND q.pidio IS NULL) AS sin_autor,
                       erp.fn_ctb_anulacion_pendiente('FACTURA', f.id) AS anulacion_pendiente,
                       NOT EXISTS (SELECT 1 FROM erp.ejecucion_presupuestaria j WHERE j.factura_proveedor_id = f.id) AS sin_asignar, f.iva_declarado,
                       w.espera AS espera_segunda, CASE WHEN a.id IS NULL AND e.estado = 'REGISTRADA' THEN erp.fn_ctb_compra_partida(f.id) END AS compra_partida,
                       erp.fn_ctb_anulacion_sin_asentar(f.id) AS anulacion_sin_asentar,
                       EXISTS (SELECT 1 FROM erp.pago_a_proveedor p WHERE p.factura_proveedor_id = f.id
                                  AND erp.fn_ctb_pago_por_reemplazar(p.id)) AS pago_por_reemplazar
                  FROM erp.factura_proveedor f
                  JOIN erp.tercero_comercial t ON t.id = f.tercero_comercial_id
                 CROSS JOIN (SELECT ?::uuid AS id) s
                 CROSS JOIN LATERAL (SELECT erp.fn_ctb_autor('FACTURA', f.id) AS cargo,
                                            erp.fn_ctb_autor('PROVEEDOR', f.tercero_comercial_id) AS alta,
                                            erp.fn_ctb_autor('ORDEN', f.orden_compra_id) AS pidio) q
                  LEFT JOIN erp.aprobacion_factura_proveedor a ON a.factura_proveedor_id = f.id
                  LEFT JOIN erp.segunda_aprobacion_factura z ON z.factura_proveedor_id = f.id
                 CROSS JOIN LATERAL (SELECT erp.fn_ctb_espera_segunda(f.id) AS espera) w
                  LEFT JOIN erp.enlace_asiento_documento l ON l.origen_id = f.id
                       AND l.origen_tipo = 'FACTURA_PROVEEDOR' AND l.hecho = 'FACTURA_APROBADA'
                 CROSS JOIN LATERAL (SELECT erp.fn_ctb_saldado('FACTURA', f.id) AS pagado) x
                 CROSS JOIN LATERAL (SELECT CASE WHEN f.estado = 'ANULADA' OR erp.fn_ctb_anulado('FACTURA', f.id) THEN 'ANULADA'
                                                 WHEN x.pagado >= f.monto THEN 'PAGADA'
                                                 WHEN x.pagado > 0 THEN 'PAGADA_PARCIAL'
                                                 WHEN a.id IS NOT NULL AND NOT w.espera THEN 'APROBADA'
                                                 ELSE f.estado END AS estado) e
                 WHERE e.estado = ANY (?::varchar[])
                   AND (?::date IS NULL OR (f.fecha_emision, f.id) < (?::date, ?::uuid))
                 ORDER BY f.fecha_emision DESC, f.id DESC
                 LIMIT ?
                """,
                        sesion,
                        ListadosDeErpRepositorio.arreglo(estados),
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(f -> new Factura(
                        f.get("id", UUID.class),
                        f.get("numero_factura", String.class),
                        f.get("tercero_comercial_id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("orden_compra_id", UUID.class),
                        f.get("fecha_emision", LocalDate.class),
                        f.get("fecha_vencimiento", LocalDate.class),
                        f.get("estado", String.class),
                        f.get("monto", BigDecimal.class),
                        f.get("monto_pagado", BigDecimal.class),
                        f.get("saldo_pendiente", BigDecimal.class),
                        ListadosDeErpRepositorio.moneda(f),
                        f.get("asiento_contable_id", UUID.class),
                        f.get("aprobada_por_la_sesion", Boolean.class),
                        f.get("cargada_por_la_sesion", Boolean.class),
                        f.get("pedida_por_la_sesion", Boolean.class),
                        f.get("sin_autor", Boolean.class),
                        f.get("anulacion_pendiente", Boolean.class),
                        f.get("sin_asignar", Boolean.class),
                        f.get("anulacion_sin_asentar", Boolean.class),
                        f.get("pago_por_reemplazar", Boolean.class),
                        f.get("iva_declarado", BigDecimal.class),
                        f.get("espera_segunda", Boolean.class),
                        f.get("compra_partida", BigDecimal.class)));
    }

    /** Lo cobrado, lo acreditado por notas, el saldo y el estado se derivan de sus movimientos, igual que en CU-104. */
    public List<CuentaPorCobrar> cuentasPorCobrar(
            DSLContext dsl, UUID sesion, List<String> estados, LocalDate antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                SELECT c.id, c.origen_tipo, c.origen_id, c.tercero_comercial_id, t.razon_social,
                       c.fecha_vencimiento, e.estado, c.monto, x.saldado - x.acreditado AS monto_cobrado, x.acreditado,
                       c.monto - x.saldado AS saldo_pendiente, c.moneda,
                       erp.fn_ctb_anulacion_pendiente('CUENTA_POR_COBRAR', c.id) AS anulacion_pendiente,
                       COALESCE(q.abrio = ?::uuid, false) AS abierta_por_la_sesion, q.abrio IS NULL AS sin_autor,
                       CASE WHEN e.estado = 'ANULADA' THEN 0 ELSE y.faltan END AS sin_asentar,
                       erp.fn_ctb_anulacion_sin_asentar(c.id) AS anulacion_sin_asentar
                  FROM erp.cuenta_por_cobrar c
                  LEFT JOIN erp.tercero_comercial t ON t.id = c.tercero_comercial_id
                 CROSS JOIN LATERAL (SELECT erp.fn_ctb_autor('CUENTA_POR_COBRAR', c.id) AS abrio) q
                 CROSS JOIN LATERAL (SELECT erp.fn_ctb_saldado('CUENTA_POR_COBRAR', c.id) AS saldado,
                                            erp.fn_ctb_acreditado(c.id) AS acreditado) x
                 CROSS JOIN LATERAL (SELECT count(*)::int AS faltan
                                       FROM (SELECT 'CUENTA_POR_COBRAR' AS origen, c.id AS id, 'CUENTA_ABIERTA' AS hecho
                                             UNION ALL
                                             SELECT 'COBRO_ERP', k.id, 'COBRO_REGISTRADO' FROM erp.cobro_cuenta_por_cobrar k
                                              WHERE k.cuenta_por_cobrar_id = c.id AND k.asiento_contable_id IS NULL
                                                AND NOT erp.fn_ctb_anulado('COBRO', k.id)
                                             UNION ALL
                                             SELECT 'NOTA_DE_CREDITO', n.id, 'NOTA_DE_CREDITO_EMITIDA'
                                               FROM erp.nota_de_credito n WHERE n.cuenta_por_cobrar_id = c.id) m
                                      WHERE NOT EXISTS (SELECT 1 FROM erp.enlace_asiento_documento l
                                                         WHERE l.origen_tipo = m.origen AND l.origen_id = m.id
                                                           AND l.hecho = m.hecho)) y
                 CROSS JOIN LATERAL (SELECT CASE WHEN erp.fn_ctb_anulado('CUENTA_POR_COBRAR', c.id) THEN 'ANULADA'
                                                 WHEN c.estado = 'INCOBRABLE' THEN c.estado
                                                 WHEN x.acreditado >= c.monto THEN 'ACREDITADA'
                                                 WHEN x.saldado >= c.monto THEN 'COBRADA'
                                                 WHEN x.saldado > x.acreditado THEN 'COBRADA_PARCIAL'
                                                 ELSE c.estado END AS estado) e
                 WHERE e.estado = ANY (?::varchar[])
                   AND (?::date IS NULL OR (c.fecha_vencimiento, c.id) < (?::date, ?::uuid))
                 ORDER BY c.fecha_vencimiento DESC, c.id DESC
                 LIMIT ?
                """,
                        sesion,
                        ListadosDeErpRepositorio.arreglo(estados),
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(f -> new CuentaPorCobrar(
                        f.get("id", UUID.class),
                        f.get("origen_tipo", String.class),
                        f.get("origen_id", UUID.class),
                        f.get("tercero_comercial_id", UUID.class),
                        f.get("razon_social", String.class),
                        f.get("fecha_vencimiento", LocalDate.class),
                        f.get("estado", String.class),
                        f.get("monto", BigDecimal.class),
                        f.get("monto_cobrado", BigDecimal.class),
                        f.get("acreditado", BigDecimal.class),
                        f.get("saldo_pendiente", BigDecimal.class),
                        ListadosDeErpRepositorio.moneda(f),
                        f.get("anulacion_pendiente", Boolean.class),
                        f.get("abierta_por_la_sesion", Boolean.class),
                        f.get("sin_autor", Boolean.class),
                        f.get("sin_asentar", Integer.class),
                        f.get("anulacion_sin_asentar", Boolean.class)));
    }

    public record Proveedor(
            UUID id,
            String razonSocial,
            String documentoFinal,
            String estado,
            boolean sinAutor,
            OffsetDateTime creadoEn) {}

    public record Orden(
            UUID id,
            String numero,
            UUID terceroId,
            String razonSocial,
            UUID centroCostoId,
            String centroCostoNombre,
            String estado,
            BigDecimal monto,
            String moneda,
            OffsetDateTime creadaEn,
            BigDecimal porFacturar,
            boolean creadaPorLaSesion) {}

    public record Factura(
            UUID id,
            String numero,
            UUID terceroId,
            String razonSocial,
            UUID ordenCompraId,
            LocalDate emision,
            LocalDate vencimiento,
            String estado,
            BigDecimal monto,
            BigDecimal pagado,
            BigDecimal saldo,
            String moneda,
            UUID asientoContableId,
            boolean aprobadaPorLaSesion,
            boolean cargadaPorLaSesion,
            boolean pedidaPorLaSesion,
            boolean sinAutor,
            boolean anulacionPendiente,
            boolean sinAsignar,
            boolean anulacionSinAsentar,
            boolean pagoPorReemplazar,
            BigDecimal ivaDeclarado,
            boolean esperaSegunda,
            BigDecimal compraPartida) {}

    public record CuentaPorCobrar(
            UUID id,
            String origenTipo,
            UUID origenId,
            UUID terceroId,
            String razonSocial,
            LocalDate vencimiento,
            String estado,
            BigDecimal monto,
            BigDecimal cobrado,
            BigDecimal acreditado,
            BigDecimal saldo,
            String moneda,
            boolean anulacionPendiente,
            boolean abiertaPorLaSesion,
            boolean sinAutor,
            int sinAsentar,
            boolean anulacionSinAsentar) {}
}
