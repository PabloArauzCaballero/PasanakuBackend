-- CU-21 · una sola orden de cobro viva por cuota (antes del indice uq_orden_cobro_viva, R-BIL-65).
-- Generado por scripts/generar_ddl.py — no editar a mano. Idempotente: la segunda corrida toca 0 filas.
UPDATE aportes.orden_cobro o
   SET estado = CASE WHEN o.expira_en <= now() THEN 'EXPIRADA' ELSE 'ANULADA' END
 WHERE o.estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA')
   AND (o.expira_en <= now()
        OR EXISTS (SELECT 1 FROM aportes.obligacion_aporte c
                    WHERE c.id = o.obligacion_id
                      AND c.estado IN ('PAGADO', 'ANULADO', 'CONDONADO', 'EXONERADO', 'CUBIERTO_POR_GARANTIA'))
        OR EXISTS (SELECT 1 FROM aportes.pago q
                    WHERE q.obligacion_id = o.obligacion_id AND q.estado = 'EN_PROCESO'
                      AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_pago h WHERE h.pago_id = q.id))
        OR EXISTS (SELECT 1 FROM aportes.orden_cobro n
                    WHERE n.obligacion_id = o.obligacion_id AND n.estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA')
                      AND n.expira_en > now() AND (n.emitida_en, n.id) > (o.emitida_en, o.id)));
