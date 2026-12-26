-- Control del catalogo de impuestos y de los cobros calculados. Solo lee; sin importes ni personas.
-- Se espera: 1 en cada `vigentes ...`, y 0 en `cobros por revisar`.
SET row_security = off;
SELECT 'vigentes ' || codigo AS que, count(*) AS cantidad FROM catalogo.impuesto WHERE vigente_hasta IS NULL GROUP BY codigo
UNION ALL
SELECT 'cobros por revisar', count(DISTINCT x.devengo_id)
  FROM (SELECT c.devengo_id FROM tarifas.calculo_impuesto c JOIN catalogo.impuesto i ON i.id = c.impuesto_id
         GROUP BY c.devengo_id, i.codigo HAVING count(*) > 1) x
 ORDER BY 1;
