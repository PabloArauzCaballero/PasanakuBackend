package bo.aportaya.erp.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Las cuentas por cobrar, para el backoffice. Mismas reglas que {@link ListadosDeErpRepositorio}: texto fijo y keyset descendente. */
@Component
public class ListadoDeCuentasPorCobrarRepositorio {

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
