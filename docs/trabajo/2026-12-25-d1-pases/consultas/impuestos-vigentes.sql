-- Control del catalogo de impuestos y de las comisiones calculadas (condicion 303). La segunda parte es de R7.
-- Solo lee; sin importes ni personas. Se espera: 1 en cada `vigentes`, y 0 en las dos `por revisar`.
-- `sin comprobar` no es un error: son las que esta consulta no puede mirar.
SET row_security = off;
WITH marcada AS (
  SELECT c.id, c.valida_hasta FROM tarifas.cotizacion_comision c
   WHERE EXISTS (SELECT 1 FROM jsonb_array_elements(CASE jsonb_typeof(c.desglose) WHEN 'array' THEN c.desglose ELSE '[]' END) l
                  WHERE l->>'concepto' IN ('IVA', 'IT') GROUP BY l->>'concepto' HAVING count(*) > 1))
SELECT 'vigentes ' || codigo AS que, count(*) AS cantidad FROM catalogo.impuesto WHERE vigente_hasta IS NULL GROUP BY codigo
UNION ALL SELECT 'comisiones por revisar', count(*) FROM tarifas.devengo_comision d JOIN marcada r ON r.id = d.cotizacion_id
UNION ALL SELECT 'cotizaciones en uso por revisar', count(*) FROM marcada r
           WHERE r.valida_hasta > now() AND NOT EXISTS (SELECT 1 FROM tarifas.devengo_comision d WHERE d.cotizacion_id = r.id)
UNION ALL SELECT 'sin comprobar', count(*) FROM tarifas.devengo_comision WHERE cotizacion_id IS NULL AND monto_impuesto > 0
 ORDER BY 1;
