-- Condicion 304. Cuantas entregas ya pagadas va a completar el pase, y cuantas quedan como estan. Solo lee y solo cuenta.
SELECT CASE WHEN e.estado NOT IN ('ENTREGADA', 'CONFIRMADA') THEN 'el proveedor pago y la entrega dice otra cosa (' || e.estado || '): avisar'
            WHEN completa > 1 THEN 'PARAR: mas de un pago confirmado para la misma entrega'
            WHEN completa = 1 AND e.fecha_entrega IS NULL AND e.monto_efectivamente_entregado = 0 THEN 'se completan solas'
            WHEN e.fecha_entrega IS NOT NULL AND e.monto_efectivamente_entregado > 0 THEN 'ya tienen fecha y monto'
            ELSE 'quedan como estan: avisar' END AS que, count(*) AS entregas
  FROM entregas.entrega_fondo e
 CROSS JOIN LATERAL (SELECT count(*) AS completa FROM entregas.orden_desembolso o
         WHERE o.entrega_id = e.id AND o.estado = 'ACREDITADA' AND o.acreditada_en IS NOT NULL AND o.moneda = e.moneda) x
 WHERE e.estado IN ('ENTREGADA', 'CONFIRMADA') OR completa > 0 GROUP BY 1 ORDER BY 1;
