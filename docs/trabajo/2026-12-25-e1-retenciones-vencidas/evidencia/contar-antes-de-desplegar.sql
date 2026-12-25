-- Lo que se soltaria al encenderlo, con el margen por omision. 've_todo' falla si la seguridad por fila esconde filas.
SELECT 1 / (CASE WHEN row_security_active('nucleo_financiero.retencion_saldo')
                   OR row_security_active('nucleo_financiero.cuenta_billetera') THEN 0 ELSE 1 END) AS ve_todo,
       r.motivo, c.moneda, c.estado AS billetera, count(r.id) AS vencidas, sum(r.monto) AS importe, min(r.expira_en) AS la_mas_vieja
  FROM (VALUES (1)) uno(x)
  LEFT JOIN nucleo_financiero.retencion_saldo r
    ON r.estado = 'VIGENTE' AND r.expira_en < now() - CASE r.motivo WHEN 'COMPRA_A_ALIADO' THEN interval '24 hours' ELSE interval '0' END
   AND NOT r.ejecucion_pendiente
   AND r.referencia_tipo IS DISTINCT FROM 'ORDEN_RETIRO'
  LEFT JOIN nucleo_financiero.cuenta_billetera c ON c.id = r.cuenta_billetera_id
 GROUP BY r.motivo, c.moneda, c.estado ORDER BY 2, 3;
