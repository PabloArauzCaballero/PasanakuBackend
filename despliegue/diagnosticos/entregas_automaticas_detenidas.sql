-- SOLO LECTURA. Entregas automaticas que no terminaron (condicion 181): cuantas, por que y cuales.
-- Correrla ANTES de prender ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA y despues de actualizar entregas.
--   psql "$BD" -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/entregas_automaticas_detenidas.sql
-- Sirve antes y despues de entregas 6.2.0; antes, el motivo sale «sin registrar» y nada figura ATASCADA.
-- Devuelve cantidades e identificadores internos: ni importes ni datos de personas.
--
--   FALLIDA          no se recupera sola: se retoma entre dos personas en Operacion > Entregas detenidas (desde 6.2.0)
--   ATASCADA         lleva seis intentos o mas; el sistema la sigue probando cada hora
--   SIN_TITULAR      el turno se quedo sin dueño: la plata espera en el grupo
--   ABIERTA_VIEJA    abierta hace mas de un dia (falta la cuenta de cobro, una medida, el turno, o el barrido apagado)
--   FALTA_RECAUDO    hace mas de un dia que espera que aportes complete el periodo
--   ABIERTA          normal: en curso hace menos de un dia
-- orden_viva = t impide emitir otra; no quiere decir que el pago siga en camino (DEVUELTA_POR_BANCO tambien cuenta): mirar ordenes.
-- row_security = off hace FALLAR la consulta si el rol no ve todas las filas, en vez de contar de menos en silencio.
\set ON_ERROR_STOP on
BEGIN TRANSACTION READ ONLY;
SET LOCAL row_security = off;
SET LOCAL statement_timeout = '60s';

\echo '== cuantas, por situacion y motivo'
WITH sagas AS (
  SELECT s.clave_negocio AS periodo_id, s.datos ->> 'grupoId' AS grupo_id, s.creado_en,
         coalesce(s.datos ->> 'espera', s.datos ->> 'retenida', 'sin registrar') AS motivo,
         CASE WHEN s.estado = 'FALLIDA' THEN 'FALLIDA'
              WHEN s.datos ->> 'retenida' IS NOT NULL THEN 'SIN_TITULAR'
              WHEN s.datos ->> 'atascadaDesde' IS NOT NULL AND s.estado = 'INICIADA' THEN 'ATASCADA'
              WHEN s.creado_en > now() - interval '1 day' THEN 'ABIERTA'
              WHEN s.estado = 'EN_CURSO' THEN 'FALTA_RECAUDO'
              ELSE 'ABIERTA_VIEJA' END AS situacion
    FROM entregas.estado_saga s
   WHERE s.tipo_saga = 'entrega-automatica' AND s.estado <> 'COMPLETADA'
)
SELECT situacion, motivo, count(*) AS periodos, min(creado_en) AS la_mas_vieja FROM sagas GROUP BY 1, 2 ORDER BY 1, 2;

\echo '== cuales (hasta 500), con el estado de su entrega y si ya tiene una orden de pago viva'
SELECT s.clave_negocio AS periodo_id, s.datos ->> 'grupoId' AS grupo_id, s.estado AS saga,
       coalesce(s.datos ->> 'espera', s.datos ->> 'retenida', 'sin registrar') AS motivo, s.creado_en,
       coalesce(e.estado, 'sin entrega') AS entrega,
       EXISTS (SELECT 1 FROM entregas.orden_desembolso o
                WHERE o.entrega_id = e.id
                  AND o.estado NOT IN ('RECHAZADA', 'FALLIDA', 'REVERSADA', 'CANCELADA')) AS orden_viva,
       coalesce((SELECT string_agg(o.estado, ', ' ORDER BY o.creada_en) FROM entregas.orden_desembolso o
                  WHERE o.entrega_id = e.id), 'sin orden') AS ordenes
  FROM entregas.estado_saga s
  LEFT JOIN entregas.entrega_fondo e ON e.periodo_id::text = s.clave_negocio
 WHERE s.tipo_saga = 'entrega-automatica' AND s.estado <> 'COMPLETADA'
 ORDER BY (s.estado = 'FALLIDA') DESC, s.creado_en, s.clave_negocio
 LIMIT 500;

ROLLBACK;
