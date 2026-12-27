-- Consulta previa al despliegue de R-TAR-29: el porcentaje de una tarifa y la alicuota de un impuesto son una fraccion entre 0 y 1.
-- El esquema agrega tres CHECK. Si una fila no los cumple, aplicar.sql falla entero y no cambia nada: conviene saberlo antes.
--
-- SOLO LECTURA. No corrige ni propone ningun valor: lo decide una persona y lo publica como version nueva.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f porcentajes_fuera_de_rango.sql
-- Devuelve una fila por valor fuera de rango y, al final, SEGUIR o PARAR.
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un «seguir» falso.
SET LOCAL row_security = off;

SELECT 'concepto_tarifa' AS tabla, id, codigo, valor_porcentual AS valor
  FROM tarifas.concepto_tarifa WHERE valor_porcentual NOT BETWEEN 0 AND 1
UNION ALL
SELECT 'regla_tarifa', r.id, c.codigo || ' · orden ' || r.orden, r.valor_porcentual
  FROM tarifas.regla_tarifa r JOIN tarifas.concepto_tarifa c ON c.id = r.concepto_tarifa_id
 WHERE r.valor_porcentual NOT BETWEEN 0 AND 1
UNION ALL
SELECT 'impuesto', id, codigo, alicuota
  FROM catalogo.impuesto WHERE alicuota NOT BETWEEN 0 AND 1
 ORDER BY 1, 3;

-- :ROW_COUNT lo pone psql: cuantas filas dio la consulta de arriba. Si esa fallo, la transaccion esta cortada y esta tambien falla.
SELECT CASE WHEN :ROW_COUNT = 0 THEN 'SEGUIR' ELSE 'PARAR' END AS resultado;
ROLLBACK;
