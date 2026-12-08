-- F1.S1.M6 · Importes de grupos nunca negativos (ANF-DINERO-001, regla 91.2.2). Rehecho desde el modelo.
-- Cada caso corre con el rol de la aplicacion (svc_grupos) y se deshace siempre (P0099). UPDATE sobre una
-- fila existente; si la tabla no tiene filas en la base, el caso se declara SIN_FILAS y queda la prueba del CHECK.
\set QUIET on
CREATE TEMP TABLE caso(n serial, tabla text, columna text, valor text, esperado text, obtenido text);
GRANT ALL ON caso TO PUBLIC; GRANT ALL ON SEQUENCE caso_n_seq TO PUBLIC;
CREATE FUNCTION pg_temp.probar(p_tabla text, p_col text, p_valor text, p_esperado text, p_sql text) RETURNS void AS $f$
DECLARE v_c text;
BEGIN
  BEGIN
    SET LOCAL ROLE svc_grupos;
    EXECUTE p_sql;
    RAISE EXCEPTION USING ERRCODE = 'P0099';
  EXCEPTION
    WHEN check_violation THEN
      GET STACKED DIAGNOSTICS v_c = CONSTRAINT_NAME;
      RESET ROLE; INSERT INTO caso(tabla, columna, valor, esperado, obtenido) VALUES (p_tabla, p_col, p_valor, p_esperado, 'RECHAZADO ' || v_c);
      RETURN;
    WHEN SQLSTATE 'P0099' THEN
      RESET ROLE; INSERT INTO caso(tabla, columna, valor, esperado, obtenido) VALUES (p_tabla, p_col, p_valor, p_esperado, 'ACEPTADO');
      RETURN;
    WHEN OTHERS THEN
      RESET ROLE; INSERT INTO caso(tabla, columna, valor, esperado, obtenido) VALUES (p_tabla, p_col, p_valor, p_esperado, 'ERROR ' || SQLSTATE || ' ' || SQLERRM);
      RETURN;
  END;
END $f$ LANGUAGE plpgsql;
DO $$
DECLARE c RECORD; v TEXT; n int;
BEGIN
  FOR c IN SELECT * FROM (VALUES
      ('traspaso_cupo','deuda_transferida'),('periodo','monto_objetivo'),('periodo','monto_recaudado'),
      ('turno','monto_estimado_cobro'),('postulacion_emparejamiento','monto_deseado'),
      ('postulacion_emparejamiento','rango_monto_min'),('postulacion_emparejamiento','rango_monto_max'),
      ('propuesta_grupo','monto_aporte')) AS x(tabla, col) LOOP
    EXECUTE format('SELECT count(*) FROM grupos.%I', c.tabla) INTO n;
    IF n = 0 THEN
      INSERT INTO caso(tabla, columna, valor, esperado, obtenido) VALUES (c.tabla, c.col, '-', 'SIN_FILAS', 'SIN_FILAS');
      CONTINUE;
    END IF;
    FOREACH v IN ARRAY ARRAY['-0.01', '0.00', '0.01'] LOOP
      PERFORM pg_temp.probar(c.tabla, c.col, v, CASE WHEN v::numeric < 0 THEN 'RECHAZADO' ELSE 'ACEPTADO' END,
        format('UPDATE grupos.%I SET %I = %s WHERE id = (SELECT id FROM grupos.%I ORDER BY id LIMIT 1)', c.tabla, c.col, v, c.tabla));
    END LOOP;
  END LOOP;
END $$;
\echo '--- caso por caso'
SELECT tabla, columna, valor, esperado, obtenido, CASE WHEN obtenido LIKE esperado||'%' OR esperado='SIN_FILAS' THEN 'OK' ELSE 'FALLA' END AS veredicto FROM caso ORDER BY n;
\echo '--- constraints presentes (modelo -> base)'
SELECT conrelid::regclass AS tabla, conname, pg_get_constraintdef(oid) FROM pg_constraint
 WHERE conname IN ('ck_traspaso_cupo_deuda_transferida','ck_periodo_monto_objetivo','ck_periodo_monto_recaudado','ck_turno_monto_estimado_cobro','ck_postulacion_emparejamiento_monto_deseado','ck_postulacion_emparejamiento_rango_monto_min','ck_postulacion_emparejamiento_rango_monto_max','ck_propuesta_grupo_monto_aporte') ORDER BY 1,2;
\echo '--- ck_pago_canal intacto (7 canales)'
SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname='ck_pago_canal';
\echo '--- tablas sin filas: copia con los CHECK (sin FK ni NOT NULL), negativo debe dar 23514 y 0 debe pasar'
DO $$
DECLARE c RECORD; v TEXT; r TEXT;
BEGIN
  FOR c IN SELECT * FROM (VALUES
      ('traspaso_cupo','deuda_transferida'),('postulacion_emparejamiento','monto_deseado'),
      ('postulacion_emparejamiento','rango_monto_min'),('postulacion_emparejamiento','rango_monto_max'),
      ('propuesta_grupo','monto_aporte')) AS x(tabla, col) LOOP
    EXECUTE format('CREATE TEMP TABLE cp (LIKE grupos.%I INCLUDING CONSTRAINTS) ON COMMIT DROP', c.tabla);
    PERFORM 1;
    FOR r IN SELECT attname FROM pg_attribute WHERE attrelid='pg_temp.cp'::regclass AND attnum>0 AND NOT attisdropped LOOP
      EXECUTE format('ALTER TABLE cp ALTER COLUMN %I DROP NOT NULL', r);
    END LOOP;
    FOREACH v IN ARRAY ARRAY['-0.01','0.00','0.01'] LOOP
      BEGIN
        EXECUTE format('INSERT INTO cp(%I) VALUES (%s)', c.col, v);
        RAISE NOTICE '% %.%  -> ACEPTADO', v, c.tabla, c.col;
      EXCEPTION WHEN check_violation THEN
        RAISE NOTICE '% %.%  -> RECHAZADO 23514', v, c.tabla, c.col;
      END;
    END LOOP;
    DROP TABLE cp;
  END LOOP;
END $$;
