-- Politicas de mora que quedarian sin moneda al aplicar R-GRP-23 (condicion 156): sus grupos dejan de tener recargo.
--
-- SOLO LECTURA. Correrlo ANTES de desplegar, en cada ambiente, con un rol que lea aportes y grupos. Con filas: la moneda la carga
-- quien definio esa politica; no se supone BOB. Hasta entonces esa politica no genera recargo. Tambien sirve despues.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f politicas_de_mora_sin_moneda.sql
-- Devuelve una fila por politica y, al final, SEGUIR o PARAR.
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un «seguir» falso.
SET LOCAL row_security = off;

SELECT p.id AS politica_id,
       CASE WHEN p.grupo_id IS NULL THEN 'GLOBAL' ELSE 'DE UN GRUPO' END AS alcance,
       p.grupo_id, p.tipo_recargo, p.valor_recargo, p.tope_recargo, p.vigente_desde
  FROM aportes.politica_mora p
  LEFT JOIN grupos.grupo g ON g.id = p.grupo_id
 WHERE to_jsonb(p) ->> 'moneda' IS NULL
   AND g.moneda IS NULL
   AND NOT (p.grupo_id IS NULL AND p.tipo_recargo = 'PORCENTUAL' AND p.valor_recargo = 2.00 AND p.tope_recargo = 100.00)
 ORDER BY p.vigente_desde, p.id;

-- :ROW_COUNT lo pone psql: cuantas filas dio la consulta de arriba. Si esa fallo, la transaccion esta cortada y esta tambien.
SELECT CASE WHEN :ROW_COUNT = 0 THEN 'SEGUIR' ELSE 'PARAR' END AS resultado;
ROLLBACK;
