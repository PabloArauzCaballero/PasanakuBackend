-- SOLO LECTURA. Reembolsos que aportes da por EJECUTADOS y que no volvieron a ninguna billetera.
-- Causa conocida: hasta el 2026-12-25 el reembolso de una cuota pagada por QR se descartaba sin devolver la plata.
--   psql -v ON_ERROR_STOP=1 -f reembolsos_ejecutados_sin_devolver.sql
-- Un reembolso de los ultimos minutos puede estar en camino. No pegar la salida en el repositorio: son importes.
BEGIN TRANSACTION READ ONLY;
-- Las politicas de fila esconden todo a un rol comun: sin esto, un rol sin permiso responderia «0 filas» en vez de fallar.
SET LOCAL row_security = off;

SELECT r.id AS reembolso_id, p.canal, r.monto, r.moneda, h.fecha_hora AS ejecutado_en
  FROM aportes.reembolso r
  JOIN aportes.pago p ON p.id = r.pago_id
  JOIN aportes.historial_estado_reembolso h ON h.reembolso_id = r.id AND h.estado_nuevo = 'EJECUTADO'
 WHERE NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    WHERE t.tipo = 'DEVOLUCION' AND t.origen_id = r.id)
 ORDER BY h.fecha_hora;

ROLLBACK;
