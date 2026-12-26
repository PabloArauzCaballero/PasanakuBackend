-- Condicion 303. Solo lee; sin importes ni personas. Valores esperados y que hacer: en la guia del pase.
SET row_security = off;
WITH marcada AS (
  SELECT c.id, c.valida_hasta FROM tarifas.cotizacion_comision c
   WHERE EXISTS (SELECT 1 FROM jsonb_array_elements(CASE jsonb_typeof(c.desglose) WHEN 'array' THEN c.desglose ELSE '[]' END) l
                  WHERE l->>'concepto' IN ('IVA', 'IT') GROUP BY l->>'concepto' HAVING count(*) > 1))
SELECT 'vigentes ' || codigo AS que, count(*) AS cantidad FROM catalogo.impuesto WHERE vigente_hasta IS NULL GROUP BY codigo
UNION ALL SELECT 'codigos distintos a la vez', count(DISTINCT a.codigo) FROM catalogo.impuesto a
            JOIN catalogo.impuesto b ON b.codigo = a.codigo AND b.vigente_desde > a.vigente_desde AND (a.vigente_hasta IS NULL OR a.vigente_hasta >= b.vigente_desde)
           WHERE a.alicuota <> b.alicuota OR a.tipo_calculo <> b.tipo_calculo
              OR (b.vigente_hasta IS NOT NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > b.vigente_hasta))
UNION ALL SELECT 'comisiones por revisar', count(*) FROM tarifas.devengo_comision d JOIN marcada r ON r.id = d.cotizacion_id
UNION ALL SELECT 'cotizaciones en uso por revisar', count(*) FROM marcada r
           WHERE r.valida_hasta > now() AND NOT EXISTS (SELECT 1 FROM tarifas.devengo_comision d WHERE d.cotizacion_id = r.id)
UNION ALL SELECT 'sin comprobar', count(*) FROM tarifas.devengo_comision WHERE cotizacion_id IS NULL AND monto_impuesto > 0
 ORDER BY 1;
