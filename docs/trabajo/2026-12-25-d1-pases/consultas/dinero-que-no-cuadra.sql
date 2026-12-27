-- Solo lectura. Cada fila de dinero que no cuadra, con su identificador: «clave|que es». Se guarda en el servidor y no se copia a ningun lado.
-- La clave es la misma antes y despues del pase: asi «confirmar» separa lo nuevo de lo que ya estaba. La ultima linea dice que se leyo entera.
SET row_security = off; -- si no puede ver todas las filas, da error en vez de contar de menos
WITH libro AS (SELECT clave_idempotencia FROM nucleo_financiero.transaccion_billetera WHERE estado IN ('APLICADA', 'REVERSADA') AND clave_idempotencia LIKE 'aporte-cobrado:%'),
rechazo AS (SELECT DISTINCT payload->>'pagoId' AS pago FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.aporte_no_aplicado'),
cuota AS (SELECT id, monto_pagado FROM aportes.obligacion_aporte WHERE estado IN ('PAGADO', 'PAGADO_PARCIAL')),
fila AS (
  SELECT 'cobro:' || p.id AS clave, 'cuota pagada sin su cobro en el libro' AS que
    FROM aportes.pago p JOIN cuota q ON q.id = p.obligacion_id LEFT JOIN rechazo r ON r.pago = p.id::text
   WHERE p.estado = 'ACREDITADO' AND (r.pago IS NOT NULL OR p.canal IN ('BILLETERA_MOVIL', 'QR_INTEROPERABLE'))
     AND NOT EXISTS (SELECT 1 FROM libro l WHERE l.clave_idempotencia = 'aporte-cobrado:' || p.id)
  UNION ALL
  SELECT 'cuota:' || q.id || ':' || (q.monto_pagado - s.pagado), 'cuota pagada sin pagos que alcancen'
    FROM cuota q CROSS JOIN LATERAL (SELECT COALESCE(sum(p.monto), 0) AS pagado FROM aportes.pago p WHERE p.obligacion_id = q.id AND p.estado = 'ACREDITADO') s
   WHERE q.monto_pagado > s.pagado
  UNION ALL
  SELECT 'entrega:' || e.id, 'entrega sin su asiento' FROM entregas.entrega_fondo e
   WHERE e.estado IN ('ENTREGADA', 'CONFIRMADA') AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a WHERE a.origen_tipo = 'ENTREGA' AND a.origen_id = e.id)
)
SELECT clave, que FROM (SELECT clave, que, 0 AS orden FROM fila UNION ALL SELECT 'leido', 'entero', 1) x ORDER BY orden, clave;
