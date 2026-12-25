-- Solo lectura (condicion 172). Cuotas que figuran pagadas aunque su pago se reverso y la plata ya volvio a la billetera. Corre sobre el
-- esquema de antes y el de ahora, con un rol que lea nucleo_financiero y aportes. Un numero mayor que cero no frena el despliegue: es
-- plata que le falta al grupo y la resuelve una persona de Tesoreria; nada se corrige solo. Un reverso de hace segundos puede aparecer
-- un momento, hasta que aportes recibe el aviso.
-- 1. Cuantas, por moneda. Sin filas quiere decir ninguna.
WITH devuelto AS (
  SELECT t.id AS transaccion_id, substring(t.clave_idempotencia FROM '^aporte-cobrado:([0-9a-f-]{36})$')::uuid AS pago_id,
         r.id AS reverso_id, r.transaccion_reverso_id
    FROM nucleo_financiero.reverso_transaccion r
    JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_original_id
   WHERE t.origen_tipo = 'OBLIGACION_APORTE' AND t.clave_idempotencia LIKE 'aporte-cobrado:%'
     AND r.transaccion_reverso_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.reverso_transaccion d
                      WHERE d.transaccion_original_id = r.transaccion_reverso_id AND d.transaccion_reverso_id IS NOT NULL)
), caso AS (
  SELECT d.*, p.obligacion_id, p.monto, p.moneda
    FROM devuelto d JOIN aportes.pago p ON p.id = d.pago_id
   WHERE COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                    WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) <> 'REVERSADO'
)
SELECT moneda, count(*) AS cuotas_pagadas_con_la_plata_devuelta, SUM(monto) AS importe FROM caso GROUP BY moneda;

-- 2. Cuales, para Tesoreria. Solo identificadores; con_reembolso dice si el pago tenia un reembolso y en que estado esta.
WITH devuelto AS (
  SELECT t.id AS transaccion_id, substring(t.clave_idempotencia FROM '^aporte-cobrado:([0-9a-f-]{36})$')::uuid AS pago_id,
         r.id AS reverso_id, r.transaccion_reverso_id
    FROM nucleo_financiero.reverso_transaccion r
    JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_original_id
   WHERE t.origen_tipo = 'OBLIGACION_APORTE' AND t.clave_idempotencia LIKE 'aporte-cobrado:%'
     AND r.transaccion_reverso_id IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.reverso_transaccion d
                      WHERE d.transaccion_original_id = r.transaccion_reverso_id AND d.transaccion_reverso_id IS NOT NULL)
)
SELECT d.reverso_id, d.transaccion_id, d.pago_id, p.obligacion_id,
       (SELECT string_agg(COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                                     WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), r.estado), ', ')
          FROM aportes.reembolso r WHERE r.pago_id = p.id) AS con_reembolso
  FROM devuelto d JOIN aportes.pago p ON p.id = d.pago_id
 WHERE COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_pago h
                  WHERE h.pago_id = p.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), p.estado) <> 'REVERSADO'
 ORDER BY d.reverso_id;
