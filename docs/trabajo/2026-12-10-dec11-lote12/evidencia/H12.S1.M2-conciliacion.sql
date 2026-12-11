-- E-H12-02 (solo lectura). Saldos por tipo de billetera vs. el mayor.
SELECT tipo, moneda, count(*) cuentas, sum(saldo_disponible) disponible, sum(saldo_retenido) retenido, sum(saldo_total) total
  FROM nucleo_financiero.cuenta_billetera GROUP BY 1,2 ORDER BY 1;
SELECT c.codigo, c.nombre, sum(m.haber) - sum(m.debe) AS saldo_acreedor
  FROM nucleo_financiero.movimiento_contable m JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
 GROUP BY 1,2 ORDER BY 1;
-- Cuadre por asiento: debe = haber en TODOS
SELECT count(*) asientos, count(*) FILTER (WHERE d <> h) descuadrados FROM
 (SELECT a.id, sum(m.debe) d, sum(m.haber) h FROM nucleo_financiero.asiento_contable a JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id GROUP BY 1) x;
