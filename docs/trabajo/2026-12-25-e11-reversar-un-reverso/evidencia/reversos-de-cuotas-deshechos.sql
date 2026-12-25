-- Solo lectura (condicion 178). Reversos de una cuota, o de su reembolso, que ya se deshicieron: la plata cambio de lado y aportes no se
-- entero. Corre sobre el esquema de antes y el de ahora. No frena el despliegue: los mira una persona, nada se corrige solo.
SELECT raiz.moneda, count(*) AS reversos_de_cuotas_deshechos, SUM(raiz.monto_total) AS importe
  FROM nucleo_financiero.transaccion_billetera deshace
  JOIN nucleo_financiero.transaccion_billetera reverso ON reverso.id = deshace.origen_id AND reverso.tipo = 'REVERSO'
  JOIN nucleo_financiero.transaccion_billetera raiz ON raiz.id = reverso.origen_id AND raiz.origen_tipo = 'OBLIGACION_APORTE'
 WHERE deshace.tipo = 'REVERSO'
 GROUP BY raiz.moneda;
