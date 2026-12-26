-- CU-134 · lleva al final del dia de La Paz los plazos de defensa ABIERTOS que se guardaron con el cierre anterior.
--
-- Cuando:  una vez por entorno, con `identidad` YA desplegado y sin ninguna replica anterior atendiendo. Si se corre antes, no
--          rompe nada, pero los plazos que se abran en el medio quedan sin corregir: se vuelve a correr.
--          Conviene entre las 08:00 y las 18:00 de La Paz: a esa hora no hay plazos vencidos en las ultimas 4 horas.
-- Uso:     psql -X -v ON_ERROR_STOP=1 -f docs/operacion/plazos-de-medida-corregir.sql
-- Rol:     el administrador de la base. Con el de un servicio da error y no cambia nada (`svc_identidad` no lee la bitacora).
--
-- Que hace: suma 4 horas (19:59:59 -> 23:59:59 de La Paz) a los plazos de descargo y de apelacion que siguen abiertos. Nunca resta.
-- Repetir:  la segunda corrida no encuentra ninguno: la hora guardada ya es otra. Los que crea el calculo actual tampoco entran.
-- Rastro:   una fila por plazo en `comun.bitacora_evento` (entidad `expediente_medida_cuenta`, origen MIGRACION) con el valor
--           anterior y el nuevo.
-- No reabre los vencidos en las ultimas 4 horas: los deja anotados en la bitacora, una sola vez, y los lista para que decida
-- Cumplimiento.
-- A la vez que la app: cada fila se vuelve a comprobar despues de esperar su turno. Si la persona apelo o el trabajo diario la
-- cerro primero, no se toca. No hace falta apagar nada.
-- Es todo o nada: una sola transaccion.
DO $corregir$
DECLARE
  c_motivo CONSTANT text := 'Plazo de defensa: pasa de las 19:59:59 a las 23:59:59 de La Paz del mismo dia';
  c_vencido CONSTANT text := 'Plazo de defensa vencido a las 19:59:59 de La Paz y no a las 23:59:59: decide Cumplimiento';
  v_descargo INT;
  v_apelacion INT;
  v RECORD;
  v_recien INT := 0;
BEGIN
  PERFORM set_config('app.rol', 'sistema', true);
  PERFORM set_config('lock_timeout', '30s', true);

  WITH corregidos AS (
    UPDATE identidad.expediente_medida_cuenta e
       SET fecha_limite_descargo = e.fecha_limite_descargo + interval '4 hours', version = e.version + 1
     WHERE e.cerrada_en IS NULL AND e.resultado_decision IS NULL
       AND (e.fecha_limite_descargo AT TIME ZONE 'America/La_Paz')::time = TIME '19:59:59'
       AND e.fecha_limite_descargo > now()
    RETURNING e.id, e.fecha_limite_descargo AS nueva
  )
  INSERT INTO comun.bitacora_evento
      (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados, motivo, fecha_hora)
  SELECT 'expediente_medida_cuenta', id, 'ACTUALIZACION', 'MIGRACION', gen_random_uuid(),
         jsonb_build_object('fecha_limite_descargo', nueva - interval '4 hours'),
         jsonb_build_object('fecha_limite_descargo', nueva), 'fecha_limite_descargo', c_motivo, now()
    FROM corregidos;
  GET DIAGNOSTICS v_descargo = ROW_COUNT;

  WITH corregidos AS (
    UPDATE identidad.expediente_medida_cuenta e
       SET fecha_limite_apelacion = e.fecha_limite_apelacion + interval '4 hours', version = e.version + 1
     WHERE e.cerrada_en IS NULL AND e.estado = 'DECIDIDA'
       AND (e.fecha_limite_apelacion AT TIME ZONE 'America/La_Paz')::time = TIME '19:59:59'
       AND e.fecha_limite_apelacion > now()
    RETURNING e.id, e.fecha_limite_apelacion AS nueva
  )
  INSERT INTO comun.bitacora_evento
      (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados, motivo, fecha_hora)
  SELECT 'expediente_medida_cuenta', id, 'ACTUALIZACION', 'MIGRACION', gen_random_uuid(),
         jsonb_build_object('fecha_limite_apelacion', nueva - interval '4 hours'),
         jsonb_build_object('fecha_limite_apelacion', nueva), 'fecha_limite_apelacion', c_motivo, now()
    FROM corregidos;
  GET DIAGNOSTICS v_apelacion = ROW_COUNT;

  FOR v IN
    INSERT INTO comun.bitacora_evento (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, motivo, fecha_hora)
    SELECT 'expediente_medida_cuenta', e.id, 'ACTUALIZACION', 'MIGRACION', gen_random_uuid(),
           jsonb_build_object('estado', e.estado, 'vencio', p.vencio), c_vencido, now()
      FROM identidad.expediente_medida_cuenta e
     CROSS JOIN LATERAL (SELECT CASE WHEN e.estado = 'DECIDIDA' THEN e.fecha_limite_apelacion
                                     WHEN e.resultado_decision IS NULL THEN e.fecha_limite_descargo END AS vencio) p
     WHERE e.cerrada_en IS NULL
       AND (p.vencio AT TIME ZONE 'America/La_Paz')::time = TIME '19:59:59'
       AND p.vencio <= now() AND p.vencio > now() - interval '4 hours'
       AND NOT EXISTS (SELECT 1 FROM comun.bitacora_evento b
                        WHERE b.entidad = 'expediente_medida_cuenta' AND b.entidad_id = e.id AND b.motivo = c_vencido)
    RETURNING entidad_id, valor_anterior
  LOOP
    v_recien := v_recien + 1;
    RAISE NOTICE 'decide Cumplimiento: expediente % %', v.entidad_id, v.valor_anterior;
  END LOOP;

  RAISE NOTICE 'descargo corregidos: %', v_descargo;
  RAISE NOTICE 'apelacion corregidos: %', v_apelacion;
  RAISE NOTICE 'vencidos en las ultimas 4 horas, sin tocar: %', v_recien;
END $corregir$;
