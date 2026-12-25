-- H2.M3 · F1.L3.M08 · ¿rechaza la base un importe negativo en las tablas de importes de `grupos`?
-- Copia temporal con LIKE ... INCLUDING CONSTRAINTS (copia los CHECK de verdad), sin NOT NULL para llegar al CHECK.
\set ON_ERROR_STOP off
DO $$
DECLARE r record; v text;
BEGIN
  FOR r IN SELECT * FROM (VALUES
     ('grupo','monto_aporte'),('periodo','monto_objetivo'),('periodo','monto_recaudado'),('turno','monto_estimado_cobro'),
     ('propuesta_grupo','monto_aporte'),('postulacion_emparejamiento','monto_deseado'),
     ('postulacion_emparejamiento','rango_monto_min'),('postulacion_emparejamiento','rango_monto_max')) t(tabla,col)
  LOOP
    EXECUTE format('CREATE TEMP TABLE tmp_%I (LIKE grupos.%I INCLUDING CONSTRAINTS)', r.tabla, r.tabla);
    FOR v IN SELECT column_name FROM information_schema.columns WHERE table_schema='grupos' AND table_name=r.tabla LOOP
      EXECUTE format('ALTER TABLE tmp_%I ALTER COLUMN %I DROP NOT NULL', r.tabla, v);
    END LOOP;
    BEGIN
      EXECUTE format('INSERT INTO tmp_%I (%I) VALUES (-1.00)', r.tabla, r.col);
      RAISE NOTICE '% . % = -1.00 -> ACEPTADO (sin CHECK)', r.tabla, r.col;
    EXCEPTION WHEN check_violation THEN
      RAISE NOTICE '% . % = -1.00 -> RECHAZADO: %', r.tabla, r.col, SQLERRM;
    END;
    EXECUTE format('DROP TABLE tmp_%I', r.tabla);
  END LOOP;
END $$;
SELECT table_name, column_name FROM information_schema.columns WHERE table_schema='grupos' AND column_name='moneda';
