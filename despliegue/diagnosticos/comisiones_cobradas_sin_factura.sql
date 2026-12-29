-- Antes de desplegar el calculo del IVA en el servidor (condicion 155): comisiones cobradas que todavia no tienen factura. Son las
-- que se facturaran con el metodo de la fecha de la comision, porque no tienen el impuesto anotado. Solo lee; no muestra personas.
SET LOCAL row_security = off;

SELECT date_trunc('month', d.fecha_devengo AT TIME ZONE 'America/La_Paz')::date AS mes, d.moneda,
       count(*) AS comisiones, sum(d.monto_total) AS cobrado, sum(d.monto_impuesto) AS impuesto_cotizado
  FROM tarifas.devengo_comision d
 WHERE EXISTS (SELECT 1 FROM tarifas.cargo_comision c WHERE c.devengo_id = d.id AND c.estado = 'COBRADO')
   AND NOT EXISTS (SELECT 1 FROM tarifas.factura_electronica f WHERE f.devengo_id = d.id)
 GROUP BY 1, 2
 ORDER BY 1, 2;
