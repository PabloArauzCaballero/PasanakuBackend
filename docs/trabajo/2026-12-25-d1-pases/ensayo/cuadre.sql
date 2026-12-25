-- Debe y haber del mayor, por moneda, y asientos que no cuadran (tiene que dar 0).
SELECT moneda, sum(debe) AS debe, sum(haber) AS haber, count(*) AS movimientos FROM nucleo_financiero.movimiento_contable GROUP BY moneda ORDER BY moneda;
SELECT 'asientos descuadrados', count(*) FROM (SELECT asiento_id FROM nucleo_financiero.movimiento_contable GROUP BY asiento_id, moneda HAVING sum(debe) <> sum(haber)) x;
