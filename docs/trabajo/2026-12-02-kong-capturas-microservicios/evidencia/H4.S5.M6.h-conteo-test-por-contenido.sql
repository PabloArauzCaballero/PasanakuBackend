-- H4.S5.M6 · conteo de verificacion en TEST POR CONTENIDO (F-1 de REV-I7). Solo lectura.
-- psql "$TEST_URL" -v ON_ERROR_STOP=1 -f conteo_test.sql
SET row_security = off;
SELECT format(
  'SELECT %1$L AS tabla, (SELECT count(*) FROM auditoria.%1$I) AS origen, (SELECT count(*) FROM cumplimiento.%1$I) AS destino, '
  '(SELECT count(*) FROM (SELECT %2$s FROM auditoria.%1$I EXCEPT SELECT %2$s FROM cumplimiento.%1$I) x) AS aud_menos_cum, '
  '(SELECT count(*) FROM (SELECT %2$s FROM cumplimiento.%1$I EXCEPT SELECT %2$s FROM auditoria.%1$I) x) AS cum_menos_aud',
  t, (SELECT string_agg(quote_ident(column_name), ', ' ORDER BY ordinal_position)
        FROM information_schema.columns WHERE table_schema = 'auditoria' AND table_name = t))
FROM unnest(ARRAY['regla_cumplimiento', 'lista_restrictiva_externa', 'reporte_operacion_sospechosa',
                  'alerta_cumplimiento', 'coincidencia_lista']) AS t
\gexec
-- Precondicion para desplegar el contract: aud_menos_cum = 0 en las cinco (lo que el contract exige).
-- cum_menos_aud > 0 no pierde datos (queda en cumplimiento), pero si aud_menos_cum tambien es > 0
-- en la misma tabla es una fila cambiada en los dos lados: la revisa una persona antes de contraer.
