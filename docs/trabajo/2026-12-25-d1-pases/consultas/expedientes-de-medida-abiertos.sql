-- Expedientes de medidas sobre cuentas que siguen abiertos. SOLO LECTURA. Cantidades por estado, sin personas ni identificadores.
-- Si el rol no ve todas las filas, da error. La primera linea es el total: tiene que dar 0. Con mas de 0 se avisa a la orquestadora antes de seguir.
SET row_security = off;
SELECT 'total' AS estado, count(*) AS abiertos FROM identidad.expediente_medida_cuenta WHERE cerrada_en IS NULL
UNION ALL
SELECT * FROM (SELECT estado::text, count(*) FROM identidad.expediente_medida_cuenta WHERE cerrada_en IS NULL GROUP BY 1 ORDER BY 1) x;
