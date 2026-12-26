-- CU-134 · vuelve a calcular los plazos de defensa ABIERTOS que se guardaron mas cortos de lo que corresponde.
--
-- Cuando:  una vez por entorno, con `identidad` YA desplegado y sin ninguna replica anterior atendiendo. Antes, correr
--          plazos-de-medida-contar.sql y mirar si hay casos decididos o firmes antes de tiempo: este guion no los toca.
-- Uso:     psql -X -v ON_ERROR_STOP=1 -f docs/operacion/plazos-de-medida-recalcular.sql
-- Rol:     el administrador de la base o `svc_identidad`. Con otro rol da error y no cambia nada.
--
-- Que hace: cuenta de nuevo desde `notificada_en` (descargo) y `decidida_en` (apelacion), en dias habiles de Bolivia y hasta las
--           23:59:59 del ultimo. NUNCA acorta: si el guardado es igual o mas largo, queda. No mira la hora guardada, asi que da lo
--           mismo si antes se corrio otra correccion.
-- No toca:  lo decidido, lo firme, lo cerrado, ni el plazo que tiene la casa para resolver una apelacion (alargarlo perjudica a la
--           persona).
-- Repetir:  la segunda corrida cambia 0.
-- Rastro:   una fila por plazo en `comun.bitacora_evento` (entidad `expediente_medida_cuenta`, origen MIGRACION).
-- Feriados: si falta cargar un anio que la cuenta necesita, falla con aviso y no cambia nada.
-- A la vez que la app: cada fila se comprueba otra vez despues de esperar su turno. Si la persona apelo o alguien decidio primero,
--           no se toca. Es una sola transaccion: todo o nada.
DO $recalcular$
DECLARE
  c_motivo CONSTANT text := 'Plazo de defensa recalculado en dias habiles de Bolivia, sin acortar';
  v RECORD;
  v_desde TIMESTAMPTZ;
  v_dias INT;
  v_dia DATE;
  v_contados INT;
  v_correcto TIMESTAMPTZ;
  v_descargo INT := 0;
  v_apelacion INT := 0;
BEGIN
  PERFORM set_config('app.rol', 'sistema', true);
  PERFORM set_config('lock_timeout', '30s', true);

  FOR v IN
    SELECT e.id, e.estado, e.decidida_en, e.notificada_en, e.fecha_limite_descargo, e.fecha_limite_apelacion,
           t.plazo_descargo_dias_habiles, t.plazo_apelacion_dias_habiles
      FROM identidad.expediente_medida_cuenta e JOIN identidad.politica_medida_cuenta t ON t.id = e.politica_medida_cuenta_id
     WHERE e.cerrada_en IS NULL
       AND ((e.decidida_en IS NULL AND e.notificada_en IS NOT NULL AND e.fecha_limite_descargo IS NOT NULL)
         OR (e.estado = 'DECIDIDA' AND e.fecha_limite_apelacion IS NOT NULL))
     ORDER BY e.id
       FOR UPDATE OF e
  LOOP
    IF v.decidida_en IS NULL THEN
      v_desde := v.notificada_en; v_dias := v.plazo_descargo_dias_habiles;
    ELSE
      v_desde := v.decidida_en; v_dias := v.plazo_apelacion_dias_habiles;
    END IF;

    v_dia := (v_desde AT TIME ZONE 'America/La_Paz')::date;
    v_contados := 0;
    WHILE v_contados < v_dias LOOP
      v_dia := v_dia + 1;
      IF NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil f
                      WHERE f.alcance = 'NACIONAL' AND extract(year FROM f.fecha) = extract(year FROM v_dia)) THEN
        RAISE EXCEPTION 'Faltan cargar los feriados de % en catalogo.dia_no_habil: no se cambio nada', extract(year FROM v_dia);
      END IF;
      IF extract(isodow FROM v_dia) < 6
         AND NOT EXISTS (SELECT 1 FROM catalogo.dia_no_habil f
                          WHERE f.fecha = v_dia AND f.alcance = 'NACIONAL') THEN
        v_contados := v_contados + 1;
      END IF;
    END LOOP;
    v_correcto := (v_dia + TIME '23:59:59') AT TIME ZONE 'America/La_Paz';

    IF v.decidida_en IS NULL AND v.fecha_limite_descargo < v_correcto THEN
      UPDATE identidad.expediente_medida_cuenta SET fecha_limite_descargo = v_correcto, version = version + 1 WHERE id = v.id;
      INSERT INTO comun.bitacora_evento
          (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados, motivo, fecha_hora)
      VALUES ('expediente_medida_cuenta', v.id, 'ACTUALIZACION', 'MIGRACION', gen_random_uuid(),
              jsonb_build_object('fecha_limite_descargo', v.fecha_limite_descargo),
              jsonb_build_object('fecha_limite_descargo', v_correcto), 'fecha_limite_descargo', c_motivo, now());
      v_descargo := v_descargo + 1;
    ELSIF v.decidida_en IS NOT NULL AND v.fecha_limite_apelacion < v_correcto THEN
      UPDATE identidad.expediente_medida_cuenta SET fecha_limite_apelacion = v_correcto, version = version + 1 WHERE id = v.id;
      INSERT INTO comun.bitacora_evento
          (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados, motivo, fecha_hora)
      VALUES ('expediente_medida_cuenta', v.id, 'ACTUALIZACION', 'MIGRACION', gen_random_uuid(),
              jsonb_build_object('fecha_limite_apelacion', v.fecha_limite_apelacion),
              jsonb_build_object('fecha_limite_apelacion', v_correcto), 'fecha_limite_apelacion', c_motivo, now());
      v_apelacion := v_apelacion + 1;
    END IF;
  END LOOP;

  RAISE NOTICE 'descargo recalculados: %', v_descargo;
  RAISE NOTICE 'apelacion recalculados: %', v_apelacion;
END $recalcular$;
