-- Columnas que estaban en el punto de partida y ya no estan.
SELECT d.s || '.' || d.t || '.' || x FROM public.d1_columnas d, unnest(d.c) x
 WHERE NOT EXISTS (SELECT 1 FROM information_schema.columns i WHERE i.table_schema = d.s AND i.table_name = d.t AND i.column_name = x)
 ORDER BY 1;
