-- SOLO LECTURA. Cuentas contables cuyo saldo guardado no es la suma de sus movimientos (R-CTB-22).
--   psql -v ON_ERROR_STOP=1 -f saldos_contables_distintos_del_mayor.sql
-- Se corre ANTES del despliegue que enciende la suma por movimiento: con una sola diferencia ese esquema no se aplica.
-- La salida tiene importes: no pegarla en el repositorio.
BEGIN TRANSACTION READ ONLY;
SELECT c.id, c.codigo, c.moneda, c.saldo AS guardado, l.segun_el_mayor, c.saldo - l.segun_el_mayor AS diferencia
  FROM nucleo_financiero.cuenta_contable c
 CROSS JOIN LATERAL (
       SELECT COALESCE(sum(CASE WHEN c.naturaleza = 'DEUDORA' THEN m.debe - m.haber ELSE m.haber - m.debe END), 0) AS segun_el_mayor
         FROM nucleo_financiero.movimiento_contable m WHERE m.cuenta_id = c.id) l
 WHERE c.saldo <> l.segun_el_mayor
 ORDER BY c.codigo;
COMMIT;
