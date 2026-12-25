-- Rescates acreditados antes de R-BIL-39: no dicen su orden, así que el tope no los cuenta.
-- PASO OBLIGATORIO del despliegue, con el rol dueño y ANTES de levantar los servicios nuevos:
--   sin filas  → se sigue.
--   con filas  → no se despliega `inversiones` hasta resolver cada una: se busca su orden (consulta 3), se reversa el
--                rescate viejo con CU-14 (dos personas) y se vuelve a acreditar, ya con la orden, hasta su capital.
--                No se edita la fila: el libro es de solo agregar. Si la persona ya gastó la plata, queda la obligación de
--                restitución que CU-14 registra, y decide Contabilidad.
SELECT id, origen_id AS rescate, moneda, monto_total, ocurrida_en
  FROM nucleo_financiero.transaccion_billetera
 WHERE tipo = 'RESCATE_INVERSION' AND orden_inversion_id IS NULL AND estado = 'APLICADA';

-- Créditos de rescate que quedaron pendientes con el importe viejo (capital + ganancia): el libro los va a rechazar.
SELECT i.id, i.origen_id AS rescate, i.monto, c.principal, c.neto
  FROM inversiones.instruccion_libro i
  JOIN inversiones.comprobante_inversion c ON c.origen_id = i.origen_id
 WHERE i.tipo = 'ACREDITAR' AND i.estado = 'PENDIENTE' AND i.monto > c.principal;

-- 3) La orden de cada rescate viejo (los ids salen de la primera consulta).
SELECT r.id AS rescate, p.orden_inversion_id, p.principal AS capital_invertido
  FROM inversiones.rescate_inversion r
  JOIN inversiones.posicion_inversion p ON p.id = r.posicion_inversion_id
 WHERE r.id = ANY (:'rescates'::uuid[]);
