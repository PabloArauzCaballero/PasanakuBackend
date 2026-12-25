-- Condicion 250 · retenciones de saldo con el plazo cumplido. SOLO LECTURA. Cantidades e importes, sin personas ni identificadores.
-- Origen: E1, 6e968e9c7 (la compra espera 24 h mas). Uso: la funcion `sql` de la guia del pase, con -X. Si el rol no ve todas las filas, da error de division por cero, no 0.
-- `se_suelta`: t, la resuelve el sistema al desplegar; f, queda para que la mire una persona.
SELECT 1 / (CASE WHEN row_security_active('nucleo_financiero.retencion_saldo') OR row_security_active('nucleo_financiero.cuenta_billetera') THEN 0 ELSE 1 END) AS ve_todo,
       r.motivo IN ('COMPRA_A_ALIADO', 'COMPRA_EN_MERCADO', 'APORTE_PROGRAMADO', 'ENTREGA_EN_CURSO', 'COMISION_PENDIENTE')
         AND c.estado NOT IN ('CONGELADA', 'BLOQUEADA_AUTORIDAD') AS se_suelta,
       r.motivo, c.moneda, c.estado AS billetera, count(r.id) AS vencidas, sum(r.monto) AS importe, min(r.expira_en) AS la_mas_vieja
  FROM (VALUES (1)) uno(x)
  LEFT JOIN nucleo_financiero.retencion_saldo r ON r.estado = 'VIGENTE' AND r.expira_en < now() - CASE r.motivo WHEN 'COMPRA_A_ALIADO' THEN interval '24 hours' ELSE interval '0' END
        AND NOT r.ejecucion_pendiente
        AND r.referencia_tipo IS DISTINCT FROM 'ORDEN_RETIRO'
  LEFT JOIN nucleo_financiero.cuenta_billetera c ON c.id = r.cuenta_billetera_id
 GROUP BY 2, r.motivo, c.moneda, c.estado ORDER BY 2 DESC NULLS LAST, 3, 4;
