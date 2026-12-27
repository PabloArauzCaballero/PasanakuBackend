-- SOLO LECTURA. Grupos cuya billetera no coincide con lo que el mayor dice que se les debe.
-- Causa conocida: hasta el 2026-12-25 la entrega y la cobertura del fondo escribian el mayor y no la billetera.
--   psql -v ON_ERROR_STOP=1 -f grupos_con_billetera_distinta_del_mayor.sql
-- Guardar el resultado antes de encender COMPLETAR_BILLETERAS_HABILITADO, que escribe los movimientos que faltan.
-- La salida tiene importes: no pegarla en el repositorio. Si se cambio CUENTA_LOGICA_SALDO_GRUPOS_BOB, cambiar 2.1.02.
-- La vista es temporal: vive en esta sesion y no toca el esquema.
CREATE TEMP VIEW pendientes AS
SELECT a.id AS asiento_id, a.numero, a.origen_tipo, a.origen_id, a.grupo_id, a.fecha, m.moneda,
       sum(m.debe - m.haber) AS baja_el_pozo
  FROM nucleo_financiero.asiento_contable a
  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id AND c.codigo = '2.1.02'
 WHERE a.origen_tipo IN ('ENTREGA', 'COBERTURA') AND a.estado = 'CONFIRMADO' AND a.asiento_reversa_id IS NULL
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r WHERE r.asiento_reversa_id = a.id)
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                    WHERE t.tipo = CASE a.origen_tipo WHEN 'ENTREGA' THEN 'ENTREGA_DE_FONDO' ELSE 'COBERTURA_GARANTIA' END
                      AND (t.origen_id = a.origen_id OR t.id = a.origen_id OR t.asiento_contable_id = a.id)
                      AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable d
                                       WHERE d.asiento_reversa_id = t.asiento_contable_id))
 GROUP BY a.id, m.moneda;

BEGIN TRANSACTION READ ONLY;
-- Las politicas de fila esconden todo a un rol comun: sin esto, un rol sin permiso responderia «0 filas» en vez de fallar.
SET LOCAL row_security = off;

\echo '1) Grupos que no coinciden. explicado = lo que falta mover por entregas y coberturas; lo demas tiene otra causa'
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
falta AS (SELECT grupo_id, moneda, sum(baja_el_pozo) AS monto FROM pendientes GROUP BY 1, 2)
SELECT grupo_id, moneda, COALESCE(b.saldo, 0) AS billetera, COALESCE(y.saldo, 0) AS mayor,
       COALESCE(b.saldo, 0) - COALESCE(y.saldo, 0) AS diferencia, COALESCE(f.monto, 0) AS explicado
  FROM billetera b FULL JOIN mayor y USING (grupo_id, moneda) LEFT JOIN falta f USING (grupo_id, moneda)
 WHERE COALESCE(b.saldo, 0) <> COALESCE(y.saldo, 0)
 ORDER BY abs(COALESCE(b.saldo, 0) - COALESCE(y.saldo, 0)) DESC;

\echo '2) Grupos donde esa plata ya se gasto otra vez: la billetera no alcanza para completar. Los mira Contabilidad'
SELECT b.grupo_id, b.moneda, b.saldo_disponible AS billetera, sum(p.baja_el_pozo) AS falta_mover
  FROM pendientes p
  JOIN nucleo_financiero.cuenta_billetera b ON b.grupo_id = p.grupo_id AND b.tipo = 'GRUPO' AND b.moneda = p.moneda
 GROUP BY b.id, b.grupo_id, b.moneda, b.saldo_disponible HAVING sum(p.baja_el_pozo) > b.saldo_disponible;

\echo '3) Entregas y coberturas asentadas sin grupo: no se sabe de que billetera son. Tambien a mano'
SELECT asiento_id, origen_tipo, origen_id, fecha FROM pendientes WHERE grupo_id IS NULL ORDER BY numero;

\echo '4) La misma entrega o cobertura asentada mas de una vez, sin devolucion. Con una sola fila NO se enciende: la mira Contabilidad'
SELECT a.origen_tipo, a.origen_id, count(*) AS veces, array_agg(a.id ORDER BY a.numero) AS asientos
  FROM nucleo_financiero.asiento_contable a
 WHERE a.origen_tipo IN ('ENTREGA', 'COBERTURA') AND a.estado = 'CONFIRMADO' AND a.asiento_reversa_id IS NULL
   AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable r WHERE r.asiento_reversa_id = a.id)
 GROUP BY a.origen_tipo, a.origen_id HAVING count(*) > 1 ORDER BY min(a.numero);

ROLLBACK;
