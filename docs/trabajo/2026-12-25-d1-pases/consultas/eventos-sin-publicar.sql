-- Eventos que todavia no salieron, por servicio. SOLO LECTURA: cantidades, sin contenido.
-- Uso: la funcion `sql` de la guia del pase, con -XtA. Una linea por servicio: esquema|cantidad. Recorre todas las tablas que existan.
SET default_transaction_read_only = on;
SELECT string_agg(format('SELECT %L AS servicio, count(*) FROM %I.evento_dominio WHERE estado <> %L', n.nspname, n.nspname, 'PUBLICADO'), ' UNION ALL ') || ' ORDER BY 1'
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.relname = 'evento_dominio' AND c.relkind IN ('r', 'p') \gexec
