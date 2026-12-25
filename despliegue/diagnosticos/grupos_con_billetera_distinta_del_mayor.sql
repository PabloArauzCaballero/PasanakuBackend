-- SOLO LECTURA. Grupos cuya billetera no coincide con lo que el mayor dice que se les debe.
-- Causa conocida: hasta el 2026-12-25 la entrega bajaba el mayor y no la billetera del grupo.
--   psql -v ON_ERROR_STOP=1 -f grupos_con_billetera_distinta_del_mayor.sql
-- Sin importes de personas: son saldos de grupos y sus identificadores.
BEGIN TRANSACTION READ ONLY;

\echo '1) Grupos que no coinciden, y cuanto de la diferencia explican las entregas sin movimiento'
WITH mayor AS (
  SELECT a.grupo_id, m.moneda, sum(m.haber - m.debe) AS saldo
    FROM nucleo_financiero.movimiento_contable m
    JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
    JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id AND c.codigo = '2.1.02'
   WHERE a.grupo_id IS NOT NULL GROUP BY 1, 2),
billetera AS (
  SELECT b.grupo_id, b.moneda, sum(CASE m.sentido WHEN 'CREDITO' THEN m.monto ELSE -m.monto END) AS saldo
    FROM nucleo_financiero.cuenta_billetera b
    JOIN nucleo_financiero.movimiento_billetera m ON m.cuenta_billetera_id = b.id
   WHERE b.tipo = 'GRUPO' GROUP BY 1, 2),
sin_movimiento AS (
  SELECT a.grupo_id, m.moneda, sum(m.debe) AS monto
    FROM nucleo_financiero.asiento_contable a
    JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
   WHERE a.origen_tipo = 'ENTREGA' AND a.estado = 'CONFIRMADO'
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r WHERE r.asiento_reversa_id = a.id)
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                      WHERE t.tipo = 'ENTREGA_DE_FONDO'
                        AND (t.origen_id = a.origen_id OR t.id = a.origen_id OR t.asiento_contable_id = a.id))
   GROUP BY 1, 2)
SELECT grupo_id, moneda, COALESCE(b.saldo, 0) AS billetera, COALESCE(y.saldo, 0) AS mayor,
       COALESCE(b.saldo, 0) - COALESCE(y.saldo, 0) AS diferencia, COALESCE(s.monto, 0) AS entregas_sin_movimiento
  FROM billetera b FULL JOIN mayor y USING (grupo_id, moneda) LEFT JOIN sin_movimiento s USING (grupo_id, moneda)
 WHERE COALESCE(b.saldo, 0) <> COALESCE(y.saldo, 0)
 ORDER BY abs(COALESCE(b.saldo, 0) - COALESCE(y.saldo, 0)) DESC;

\echo '2) Grupos donde ya se gasto de nuevo la plata entregada: la billetera no alcanza para completar. Los mira Contabilidad'
SELECT b.grupo_id, b.moneda, b.saldo_disponible AS billetera, sum(m.debe) AS entregas_sin_movimiento
  FROM nucleo_financiero.asiento_contable a
  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id AND m.debe > 0
  JOIN nucleo_financiero.cuenta_billetera b ON b.grupo_id = a.grupo_id AND b.tipo = 'GRUPO' AND b.moneda = m.moneda
 WHERE a.origen_tipo = 'ENTREGA' AND a.estado = 'CONFIRMADO'
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r WHERE r.asiento_reversa_id = a.id)
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    WHERE t.tipo = 'ENTREGA_DE_FONDO'
                        AND (t.origen_id = a.origen_id OR t.id = a.origen_id OR t.asiento_contable_id = a.id))
 GROUP BY b.id, b.grupo_id, b.moneda, b.saldo_disponible HAVING sum(m.debe) > b.saldo_disponible;

\echo '3) Entregas asentadas sin grupo: no se sabe de que billetera sale. Tambien a mano'
SELECT id AS asiento_id, origen_id AS entrega_id, fecha FROM nucleo_financiero.asiento_contable
 WHERE origen_tipo = 'ENTREGA' AND estado = 'CONFIRMADO' AND grupo_id IS NULL ORDER BY numero;

ROLLBACK;
