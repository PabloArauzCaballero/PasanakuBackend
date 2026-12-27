-- R-GRP-24 · antes de aplicar el esquema: politicas de mora cuyo tope no entra en (0, 100], y grupos con mas de una
-- politica propia. Las dos consultas tienen que volver vacias; si no, el esquema no aplica. Solo lee.
SELECT id, grupo_id, tope_recargo, vigente_desde
  FROM aportes.politica_mora
 WHERE tope_recargo <= 0 OR tope_recargo > 100;

SELECT grupo_id, count(*) AS politicas
  FROM aportes.politica_mora
 WHERE grupo_id IS NOT NULL
 GROUP BY grupo_id
HAVING count(*) > 1;
