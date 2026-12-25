-- Condicion 250 · entregas confirmadas y sin pagar al negocio, con el plazo vencido. SOLO LECTURA. Cantidades, sin personas.
-- Origen: E1, 6e968e9c7. Uso: la funcion `sql` de la guia del pase, con -X. Tiene que dar 0 antes de encender el trabajo de la 250.
-- Si el rol no ve todas las filas, da error de division por cero, no 0.
SELECT 1 / (CASE WHEN row_security_active('publicidad.compra_a_aliado') THEN 0 ELSE 1 END) AS ve_todo,
       c.estado, c.motivo_cierre, count(c.id) AS compras, min(c.expira_en) AS la_mas_vieja
  FROM (VALUES (1)) uno(x)
  LEFT JOIN publicidad.compra_a_aliado c ON c.estado IN ('ENTREGA_CONFIRMADA', 'PAGO_FALLIDO') AND c.expira_en < now()
 GROUP BY c.estado, c.motivo_cierre ORDER BY 2, 3;
