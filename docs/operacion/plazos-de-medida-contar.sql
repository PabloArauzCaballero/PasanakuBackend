-- CU-134 · que plazos de defensa se guardaron mas cortos de lo que corresponde. SOLO LECTURA. Correr ANTES de recalcular.
--
-- Uso:    psql -X -v ON_ERROR_STOP=1 -f docs/operacion/plazos-de-medida-contar.sql
-- Rol:    el administrador de la base o `svc_identidad`; uno sin permiso sobre la tabla da ERROR, no una lista vacia. La politica
--         de fila solo muestra expedientes al personal y al proceso: por eso declara `app.rol = sistema`, solo aca.
-- Salida: identificadores internos, estados y fechas. Ni nombres, ni causal, ni motivo.
--
-- El plazo correcto sale de cuando la persona quedo avisada (`notificada_en`) o de cuando se decidio (`decidida_en`): cinco dias
-- habiles de Bolivia, hasta las 23:59:59 del ultimo. No mira la hora guardada: da lo mismo que correccion se haya corrido antes.
--
-- caso: ABIERTO_A_RECALCULAR      sigue abierto; lo arregla plazos-de-medida-recalcular.sql
--       DECIDIDA_ANTES_DE_TIEMPO  se decidio sin descargo cuando a la persona todavia le quedaba plazo
--       FIRME_ANTES_DE_TIEMPO     quedo firme sin apelacion cuando a la persona todavia le quedaba plazo
-- Los dos ultimos NO se reabren solos: los mira Cumplimiento, uno por uno. Si hay alguno, avisar antes de seguir.
\pset pager off
BEGIN TRANSACTION READ ONLY;
SELECT set_config('app.rol', 'sistema', true) \g /dev/null

DO $anios$
DECLARE v TEXT;
BEGIN
  SELECT string_agg(DISTINCT a.anio::text, ', ') INTO v
    FROM identidad.expediente_medida_cuenta e
   CROSS JOIN LATERAL (VALUES (e.notificada_en), (e.decidida_en)) AS d (desde)
   CROSS JOIN LATERAL (VALUES (extract(year FROM d.desde AT TIME ZONE 'America/La_Paz')::int),
                              (extract(year FROM (d.desde AT TIME ZONE 'America/La_Paz') + interval '12 days')::int)) AS a (anio)
   WHERE d.desde IS NOT NULL
     AND NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil f WHERE f.alcance = 'NACIONAL' AND extract(year FROM f.fecha) = a.anio);
  IF v IS NOT NULL THEN
    RAISE EXCEPTION 'Faltan cargar los feriados de % en catalogo.dia_no_habil: sin ellos la cuenta sale mal', v;
  END IF;
END $anios$;

WITH plazo AS (
  SELECT e.id, e.estado, e.cerrada_en, e.decidida_en, e.firme_en, 'DESCARGO' AS plazo, e.fecha_limite_descargo AS guardado,
         (SELECT (dia::date + TIME '23:59:59') AT TIME ZONE 'America/La_Paz'
                   FROM generate_series((e.notificada_en AT TIME ZONE 'America/La_Paz')::date + 1,
                                        (e.notificada_en AT TIME ZONE 'America/La_Paz')::date + 120, interval '1 day') AS dia
                  WHERE extract(isodow FROM dia) < 6
                    AND NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil f
                                     WHERE f.fecha = dia::date AND f.alcance = 'NACIONAL')
                  ORDER BY dia OFFSET t.plazo_descargo_dias_habiles - 1 LIMIT 1) AS correcto
    FROM identidad.expediente_medida_cuenta e JOIN identidad.politica_medida_cuenta t ON t.id = e.politica_medida_cuenta_id
   WHERE e.notificada_en IS NOT NULL AND e.fecha_limite_descargo IS NOT NULL
  UNION ALL
  SELECT e.id, e.estado, e.cerrada_en, e.decidida_en, e.firme_en, 'APELACION', e.fecha_limite_apelacion,
         (SELECT (dia::date + TIME '23:59:59') AT TIME ZONE 'America/La_Paz'
                   FROM generate_series((e.decidida_en AT TIME ZONE 'America/La_Paz')::date + 1,
                                        (e.decidida_en AT TIME ZONE 'America/La_Paz')::date + 120, interval '1 day') AS dia
                  WHERE extract(isodow FROM dia) < 6
                    AND NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil f
                                     WHERE f.fecha = dia::date AND f.alcance = 'NACIONAL')
                  ORDER BY dia OFFSET t.plazo_apelacion_dias_habiles - 1 LIMIT 1)
    FROM identidad.expediente_medida_cuenta e JOIN identidad.politica_medida_cuenta t ON t.id = e.politica_medida_cuenta_id
   WHERE e.decidida_en IS NOT NULL AND e.fecha_limite_apelacion IS NOT NULL
), caso AS (
  SELECT p.*,
         CASE WHEN p.plazo = 'DESCARGO' AND p.decidida_en IS NULL AND p.cerrada_en IS NULL THEN 'ABIERTO_A_RECALCULAR'
              WHEN p.plazo = 'APELACION' AND p.estado = 'DECIDIDA' THEN 'ABIERTO_A_RECALCULAR'
              WHEN p.plazo = 'DESCARGO' AND p.decidida_en < p.correcto
                   AND NOT EXISTS (SELECT 1 FROM identidad.evidencia_medida_cuenta v
                                    WHERE v.expediente_medida_cuenta_id = p.id AND v.tipo = 'DESCARGO') THEN 'DECIDIDA_ANTES_DE_TIEMPO'
              WHEN p.plazo = 'APELACION' AND p.firme_en < p.correcto
                   AND NOT EXISTS (SELECT 1 FROM identidad.apelacion_medida_cuenta a
                                    WHERE a.expediente_medida_cuenta_id = p.id) THEN 'FIRME_ANTES_DE_TIEMPO' END AS caso
    FROM plazo p WHERE p.guardado < p.correcto)
SELECT caso, id AS expediente_id, estado, plazo, guardado, correcto FROM caso WHERE caso IS NOT NULL ORDER BY caso, guardado, id;

ROLLBACK;
