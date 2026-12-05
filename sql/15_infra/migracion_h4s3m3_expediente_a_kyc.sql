-- H4.S3.M3 · migrate: expediente de identidad (documento, verificacion, borrador) de `identidad` a `kyc`.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): copia con nombre explicito e
-- idempotente por clave primaria. Expand: el modelo ya crea las tablas en `kyc`. Migrate: esto. Contract:
-- el DROP de las de `identidad` NO esta aca; lo enciende CONTRAER_H4S3M3 tras el conteo en TEST.
-- Conteos por NOTICE (origen, destino antes, copiadas, destino despues, faltan). Segunda corrida: 0 copiadas.
-- Los objetos de MinIO NO se mueven (AMB-F1): las columnas guardan la clave s3://, que se copia igual.
--
-- REVERSA: las filas de `identidad` no se tocan (se copia, no se mueve). Las FK cortadas se restituyen
-- reaplicando sql/20_claves de la version anterior. Lo copiado en `kyc` es un duplicado exacto por clave.

DO $h4s3m3$
DECLARE
  r RECORD;
  cols TEXT;
  cond TEXT;
  n_origen BIGINT;
  n_antes BIGINT;
  n_copiadas BIGINT;
  n_despues BIGINT;
  n_faltan BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  IF to_regclass('organizador.solicitud_organizador') IS NOT NULL THEN
    ALTER TABLE organizador.solicitud_organizador DROP CONSTRAINT IF EXISTS fk_solicitud_organizador_kyc_reforzado_id;
  END IF;
  IF to_regclass('cumplimiento.debida_diligencia') IS NOT NULL THEN
    ALTER TABLE cumplimiento.debida_diligencia DROP CONSTRAINT IF EXISTS fk_debida_diligencia_verificacion_kyc_id;
  END IF;
  FOR r IN SELECT * FROM (VALUES ('documento_identidad', 'id'), ('verificacion_kyc', 'id'), ('borrador_onboarding', 'correo')) AS m(t, pk) LOOP
    IF to_regclass(format('identidad.%I', r.t)) IS NULL THEN
      RAISE NOTICE 'H4.S3.M3 %: no existe identidad.% (base nueva o ya contraida); nada que copiar', r.t, r.t;
      CONTINUE;
    END IF;
    SELECT string_agg(quote_ident(c.column_name), ', ' ORDER BY c.ordinal_position) INTO cols
      FROM information_schema.columns c
     WHERE c.table_schema = 'kyc' AND c.table_name = r.t
       AND EXISTS (SELECT 1 FROM information_schema.columns o
                    WHERE o.table_schema = 'identidad' AND o.table_name = r.t
                      AND o.column_name = c.column_name);
    SELECT string_agg(format('d.%1$I = o.%1$I', k), ' AND ') INTO cond
      FROM unnest(string_to_array(r.pk, ', ')) AS k;
    EXECUTE format('SELECT count(*) FROM identidad.%I', r.t) INTO n_origen;
    EXECUTE format('SELECT count(*) FROM kyc.%I', r.t) INTO n_antes;
    EXECUTE format('INSERT INTO kyc.%1$I (%2$s) SELECT %2$s FROM identidad.%1$I '
                   'ON CONFLICT (%3$s) DO NOTHING', r.t, cols, r.pk);
    GET DIAGNOSTICS n_copiadas = ROW_COUNT;
    EXECUTE format('SELECT count(*) FROM kyc.%I', r.t) INTO n_despues;
    EXECUTE format('SELECT count(*) FROM identidad.%1$I o '
                   'WHERE NOT EXISTS (SELECT 1 FROM kyc.%1$I d WHERE %2$s)', r.t, cond) INTO n_faltan;
    RAISE NOTICE 'H4.S3.M3 %: origen=% destino_antes=% copiadas=% destino_despues=% faltan=%',
      r.t, n_origen, n_antes, n_copiadas, n_despues, n_faltan;
    IF n_faltan > 0 THEN
      RAISE EXCEPTION 'H4.S3.M3 %: % filas de identidad.% no quedaron en kyc.%', r.t, n_faltan, r.t, r.t;
    END IF;
  END LOOP;
  IF to_regclass('organizador.solicitud_organizador') IS NOT NULL
     AND to_regclass('organizador.diligencia_reforzada_comprobada') IS NOT NULL THEN
    INSERT INTO organizador.diligencia_reforzada_comprobada (id, usuario_id, nivel, comprobada_en)
    SELECT DISTINCT ON (s.kyc_reforzado_id) s.kyc_reforzado_id, s.usuario_id, NULL, s.fecha_solicitud
      FROM organizador.solicitud_organizador s
     WHERE s.kyc_reforzado_id IS NOT NULL
     ORDER BY s.kyc_reforzado_id, s.fecha_solicitud
    ON CONFLICT (id) DO NOTHING;
    GET DIAGNOSTICS n_copiadas = ROW_COUNT;
    RAISE NOTICE 'R-UIF-09 diligencia_reforzada_comprobada: heredadas=%', n_copiadas;
  END IF;
  PERFORM set_config('row_security', rls_previo, true);
END $h4s3m3$;
