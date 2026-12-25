-- Solo lectura. Reversos deshechos, por tipo de movimiento: solo cantidades, sin personas ni identificadores. La escribio R5.
-- No frena el pase ni corrige nada: con filas, la revisa Contabilidad.
WITH RECURSIVE cadena AS (
  SELECT d.id AS deshace, d.asiento_contable_id AS asiento, d.origen_id AS arriba
    FROM nucleo_financiero.transaccion_billetera d
    JOIN nucleo_financiero.transaccion_billetera r ON r.id = d.origen_id AND r.tipo = 'REVERSO'
   WHERE d.tipo = 'REVERSO'
  UNION ALL
  SELECT c.deshace, c.asiento, t.origen_id
    FROM cadena c JOIN nucleo_financiero.transaccion_billetera t ON t.id = c.arriba AND t.tipo = 'REVERSO'
)
SELECT o.tipo::text AS movimiento_original, o.moneda::text AS moneda,
       EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                 JOIN nucleo_financiero.cuenta_billetera b ON b.id = m.cuenta_billetera_id
                WHERE m.transaccion_id = o.id AND b.tipo = 'SOCIO_COMERCIAL') AS toca_a_un_aliado,
       count(*) AS reversos_deshechos,
       count(*) FILTER (WHERE c.asiento IS NULL AND EXISTS (
         SELECT 1 FROM nucleo_financiero.asiento_contable a
          WHERE a.id = o.asiento_contable_id OR (a.origen_tipo = 'BILLETERA' AND a.origen_id = o.id))) AS mayor_no_se_entero
  FROM cadena c JOIN nucleo_financiero.transaccion_billetera o ON o.id = c.arriba AND o.tipo <> 'REVERSO'
 GROUP BY 1, 2, 3 ORDER BY 1, 2, 3;
