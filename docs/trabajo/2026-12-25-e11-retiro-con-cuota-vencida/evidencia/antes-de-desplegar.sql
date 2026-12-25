-- Solo lectura. Reembolsos hechos a la billetera cuyo aporte no se puede ubicar por la glosa. Tiene que dar 0: uno solo no
-- quedaria descontado al terminar su grupo.
SELECT count(*) AS reembolsos_sin_aporte
  FROM nucleo_financiero.transaccion_billetera r
 WHERE r.tipo = 'DEVOLUCION' AND r.clave_idempotencia LIKE 'reembolso-ejecutado:%'
   AND NOT EXISTS (
     SELECT 1 FROM nucleo_financiero.movimiento_billetera m
       JOIN nucleo_financiero.transaccion_billetera a
         ON a.origen_tipo = 'OBLIGACION_APORTE'
        AND a.clave_idempotencia = 'aporte-cobrado:' || substring(m.glosa FROM ' del pago ([0-9a-f-]{36})$')
      WHERE m.transaccion_id = r.id);

-- Solo lectura. Movimientos cuya plata ya volvio de mas, sumando todas las vias (R-BIL-51). Corre sobre el esquema de antes.
-- Una fila por moneda; sin filas quiere decir ninguno. Un numero mayor que cero no frena el despliegue: es plata a revisar.
WITH RECURSIVE devolucion AS (
  SELECT DISTINCT a.id AS original, r.id AS devuelta, r.monto_total AS monto
    FROM nucleo_financiero.transaccion_billetera r
    JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = r.id
    JOIN nucleo_financiero.transaccion_billetera a
      ON a.origen_tipo = 'OBLIGACION_APORTE'
     AND a.clave_idempotencia = 'aporte-cobrado:' || substring(m.glosa FROM ' del pago ([0-9a-f-]{36})$')
   WHERE r.tipo = 'DEVOLUCION' AND r.clave_idempotencia LIKE 'reembolso-ejecutado:%'
  UNION ALL
  SELECT r.transaccion_original_id, t.id, t.monto_total
    FROM nucleo_financiero.reverso_transaccion r
    JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_reverso_id
   WHERE r.estado <> 'RECHAZADO'
), efecto AS (
  SELECT t.id AS original, t.id, t.monto_total::numeric AS monto, 1 AS signo
    FROM nucleo_financiero.transaccion_billetera t
   WHERE t.estado = 'APLICADA' AND EXISTS (SELECT 1 FROM devolucion d WHERE d.original = t.id)
  UNION ALL
  SELECT e.original, d.devuelta, d.monto, -e.signo FROM efecto e JOIN devolucion d ON d.original = e.id
), resto AS (
  SELECT original, SUM(signo * monto) AS queda FROM efecto GROUP BY original
)
SELECT t.moneda, count(*) AS movimientos_devueltos_de_mas, SUM(-r.queda) AS importe_de_mas
  FROM resto r JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.original
 WHERE r.queda < 0
 GROUP BY t.moneda;
