SELECT tipo, count(*) AS origenes_repetidos, sum(n) AS movimientos, string_agg(origen_id::text, ' ' ORDER BY origen_id) AS origenes
  FROM (SELECT tipo, origen_id, count(*) AS n FROM nucleo_financiero.transaccion_billetera
         WHERE tipo IN ('ENTREGA_DE_FONDO', 'COBERTURA_GARANTIA') AND origen_id IS NOT NULL
         GROUP BY 1, 2 HAVING count(*) > 1) r GROUP BY 1 ORDER BY 1;
