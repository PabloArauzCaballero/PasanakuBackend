-- En la base de publicidad. Entregadas y sin pagar con el plazo vencido: cada una se resuelve antes de encender el trabajo.
SELECT 1 / (CASE WHEN row_security_active('publicidad.compra_a_aliado') THEN 0 ELSE 1 END) AS ve_todo,
       c.estado, c.motivo_cierre, count(c.id) AS compras, min(c.expira_en) AS la_mas_vieja
  FROM (VALUES (1)) uno(x)
  LEFT JOIN publicidad.compra_a_aliado c
    ON c.estado IN ('ENTREGA_CONFIRMADA', 'PAGO_FALLIDO') AND c.expira_en < now()
 GROUP BY c.estado, c.motivo_cierre ORDER BY 2, 3;
