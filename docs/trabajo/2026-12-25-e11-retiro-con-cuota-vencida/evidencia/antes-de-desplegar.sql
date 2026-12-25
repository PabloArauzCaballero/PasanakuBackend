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
