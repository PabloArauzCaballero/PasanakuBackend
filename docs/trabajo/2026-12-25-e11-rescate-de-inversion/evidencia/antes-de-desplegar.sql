-- Rescates acreditados antes de R-BIL-39: no dicen su orden, así que el tope no los cuenta.
-- Si devuelve filas, esas órdenes se revisan a mano ANTES de seguir pagando rescates; se corrige con contra-asiento.
SELECT id, origen_id AS rescate, moneda, monto_total, ocurrida_en
  FROM nucleo_financiero.transaccion_billetera
 WHERE tipo = 'RESCATE_INVERSION' AND orden_inversion_id IS NULL AND estado = 'APLICADA';

-- Créditos de rescate que quedaron pendientes con el importe viejo (capital + ganancia): el libro los va a rechazar.
SELECT i.id, i.origen_id AS rescate, i.monto, c.principal, c.neto
  FROM inversiones.instruccion_libro i
  JOIN inversiones.comprobante_inversion c ON c.origen_id = i.origen_id
 WHERE i.tipo = 'ACREDITAR' AND i.estado = 'PENDIENTE' AND i.monto > c.principal;
