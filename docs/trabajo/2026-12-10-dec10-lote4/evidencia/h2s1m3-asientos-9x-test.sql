-- H2.S1.M3 · consulta de SOLO LECTURA para correr en TEST ANTES de quitar las cuentas 9.x (97.3.6).
-- Cuenta cuantos movimientos del mayor tocan cuentas 9.x (las sinteticas de simulacion) y su suma por moneda.
-- Si devuelve filas con movimientos > 0, esos asientos se cierran con contra-asiento (el mayor es append-only: 91.1.3); nunca con UPDATE.
-- Uso:  psql "$TEST_URL" -v ON_ERROR_STOP=1 -f h2s1m3-asientos-9x-test.sql
SELECT c.codigo, c.moneda, count(m.id) AS movimientos,
       coalesce(sum(m.debe), 0) AS suma_debe, coalesce(sum(m.haber), 0) AS suma_haber
  FROM nucleo_financiero.cuenta_contable c
  LEFT JOIN nucleo_financiero.movimiento_contable m ON m.cuenta_id = c.id
 WHERE c.codigo = '9' OR c.codigo LIKE '9.%'
 GROUP BY c.codigo, c.moneda
 ORDER BY c.codigo;
