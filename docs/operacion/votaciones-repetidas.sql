-- CU-63 (R-GRP-09) · votaciones abiertas sobre lo mismo y frenos repetidos de una votacion. SOLO LECTURA.
--
-- Correrlo ANTES de aplicar el esquema. Con filas en `VOTACION_REPETIDA`, `aplicar.sql` termina bien pero avisa y no crea
-- `uq_acuerdo_abierto`: se frena la que sobra desde el backoffice (Soporte o Riesgos, con su motivo) y se vuelve a aplicar.
-- `FRENO_REPETIDO` no tiene que traer filas: el freno toma la votacion y se escribe una sola vez. Si trae, `aplicar.sql` falla sin
-- dejar nada a medias. Que hacer entonces: frenos-repetidos.md.
--
-- Uso:    psql -X -v ON_ERROR_STOP=1 -f docs/operacion/votaciones-repetidas.sql
-- Rol:    el administrador de la base.
-- Salida: identificadores internos y fechas. Ni nombres ni el texto de la propuesta.
\pset pager off
BEGIN TRANSACTION READ ONLY;
SELECT set_config('app.rol', 'sistema', true) \g /dev/null

SELECT 'VOTACION_REPETIDA' AS caso, a.grupo_id, a.tipo, a.id AS acuerdo_id, a.abierto_en, a.cierra_en,
       (SELECT count(*) FROM grupos.voto_participante v WHERE v.acuerdo_id = a.id) AS votos
  FROM grupos.acuerdo a
 WHERE a.estado = 'ABIERTO'
   AND EXISTS (SELECT 1 FROM grupos.acuerdo b
                WHERE b.estado = 'ABIERTO' AND b.id <> a.id AND b.grupo_id = a.grupo_id AND b.tipo = a.tipo
                  AND COALESCE(b.referencia_afectada_id, b.grupo_id) = COALESCE(a.referencia_afectada_id, a.grupo_id))
 ORDER BY a.grupo_id, a.tipo, a.abierto_en;

SELECT 'FRENO_REPETIDO' AS caso, acuerdo_id, count(*) AS frenos
  FROM grupos.freno_acuerdo GROUP BY acuerdo_id HAVING count(*) > 1;

ROLLBACK;
