-- SOLO LECTURA. Cuentas de cobro rechazadas, o en revision, sin la decision de un operador detras (CU-18): cuantas y cuales.
-- Correrla antes y despues de actualizar entregas a 7.0.0.
--   psql "$BD" -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql
-- Devuelve cantidades e identificadores internos: ni numeros de cuenta ni datos de personas.
--
--   RECHAZADA     sin decision: cuando su titular la vuelve a registrar queda PENDIENTE y se verifica como la primera vez
--   EN_REVISION   sin decision: un operador la decide como la primera vez; no hace falta tocarla a mano
--   detras        PRUEBA: la rechazo el verificador de prueba · NINGUNA: no quedo registrado quien · OTRA: apunta a algo que no es
--                 una decision RECHAZADA de esa cuenta
--   decidible     f: ya tiene otra decision y no se puede decidir de nuevo; hay que mirarla
-- row_security = off hace FALLAR la consulta si el rol no ve todas las filas, en vez de contar de menos en silencio.
\set ON_ERROR_STOP on
BEGIN TRANSACTION READ ONLY;
SET LOCAL row_security = off;
SET LOCAL statement_timeout = '60s';

WITH sin_decision AS (
  SELECT c.id AS cuenta_id, c.estado_verificacion AS estado,
         CASE WHEN c.verificacion_ref IS NULL THEN 'NINGUNA'
              WHEN c.verificacion_ref LIKE 'PRUEBA:%' THEN 'PRUEBA'
              ELSE 'OTRA' END AS detras,
         NOT EXISTS (SELECT 1 FROM entregas.verificacion_cuenta_destino d
                      WHERE d.cuenta_destino_id = c.id AND d.revisa_a_id IS NULL) AS decidible
    FROM entregas.cuenta_bancaria_beneficiario c
   WHERE c.estado_verificacion IN ('RECHAZADA', 'EN_REVISION')
     AND NOT EXISTS (SELECT 1 FROM entregas.verificacion_cuenta_destino d
                      WHERE d.cuenta_destino_id = c.id AND d.decision = 'RECHAZADA' AND d.id::text = c.verificacion_ref)
)
SELECT estado, detras, decidible, count(*) AS cuentas, (array_agg(cuenta_id ORDER BY cuenta_id))[1:50] AS cuales_hasta_50
  FROM sin_decision
 GROUP BY 1, 2, 3
 ORDER BY 1, 2, 3;

ROLLBACK;
