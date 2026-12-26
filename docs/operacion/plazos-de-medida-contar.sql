-- CU-134 · cuantos plazos de defensa quedaron guardados con el cierre anterior (19:59:59 de La Paz). SOLO LECTURA.
--
-- Uso:    psql -X -v ON_ERROR_STOP=1 -f docs/operacion/plazos-de-medida-contar.sql
-- Rol:    el administrador de la base o `svc_identidad`; uno sin permiso sobre la tabla da ERROR, no 0. La politica de fila solo
--         muestra expedientes al personal y al proceso: por eso se declara `app.rol = sistema`, solo en esta transaccion.
-- Salida: cantidades. Ni identificadores ni datos de personas.
--
-- El calculo anterior guardaba 19:59:59 de La Paz; el actual, 23:59:59. La hora guardada los distingue.
DO $contar$
DECLARE v RECORD;
BEGIN
  PERFORM set_config('app.rol', 'sistema', true);
  WITH plazo AS (
    SELECT 'descargo' AS tipo, fecha_limite_descargo AS vence FROM identidad.expediente_medida_cuenta
     WHERE cerrada_en IS NULL AND resultado_decision IS NULL
    UNION ALL
    SELECT 'apelacion', fecha_limite_apelacion FROM identidad.expediente_medida_cuenta
     WHERE cerrada_en IS NULL AND estado = 'DECIDIDA'
  ), anterior AS (
    SELECT * FROM plazo WHERE (vence AT TIME ZONE 'America/La_Paz')::time = TIME '19:59:59'
  )
  SELECT count(*) FILTER (WHERE tipo = 'descargo' AND vence > now()) AS descargo,
         count(*) FILTER (WHERE tipo = 'apelacion' AND vence > now()) AS apelacion,
         count(*) FILTER (WHERE vence <= now() AND vence > now() - interval '4 hours') AS recien,
         count(*) FILTER (WHERE vence <= now() - interval '4 hours') AS vencidos
    INTO v FROM anterior;
  RAISE NOTICE 'descargo abierto, a corregir: %', v.descargo;
  RAISE NOTICE 'apelacion abierta, a corregir: %', v.apelacion;
  RAISE NOTICE 'vencidos en las ultimas 4 horas, decide una persona: %', v.recien;
  RAISE NOTICE 'vencidos antes, no se tocan: %', v.vencidos;
END $contar$;
