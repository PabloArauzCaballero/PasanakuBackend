SELECT o.estado, c.tipo AS billetera, o.moneda, count(*) AS cuantos, min(o.solicitada_en)::date AS desde,
       count(*) FILTER (WHERE o.retencion_id IS NULL) AS sin_retencion
  FROM nucleo_financiero.orden_retiro o JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
 WHERE o.estado IN ('AUTORIZADA', 'EN_PROCESO') GROUP BY 1, 2, 3 ORDER BY 1, 2, 3;
