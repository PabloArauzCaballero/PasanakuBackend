-- Una linea por tabla del punto de partida: nombre | filas | huella del contenido, sin importar el orden.
-- Solo mira las columnas que la tabla tenia ANTES del pase y que sigue teniendo (public.d1_columnas).
SELECT format($f$SELECT %L || '|' || count(*) || '|' || coalesce(sum(hashtextextended(ROW(%s)::text, 0)::numeric), 0) FROM %I.%I$f$,
              d.s || '.' || d.t, (SELECT string_agg(format('%I', x), ',' ORDER BY o) FROM unnest(d.c) WITH ORDINALITY u(x, o)
                 WHERE EXISTS (SELECT 1 FROM information_schema.columns i WHERE i.table_schema = d.s AND i.table_name = d.t AND i.column_name = x)),
              d.s, d.t)
  FROM public.d1_columnas d WHERE to_regclass(format('%I.%I', d.s, d.t)) IS NOT NULL
\gexec
