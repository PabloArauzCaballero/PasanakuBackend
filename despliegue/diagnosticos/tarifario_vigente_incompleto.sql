-- Consulta previa al despliegue (condicion 98): toda operacion que un servicio cotiza tiene su tarifa en el tarifario GENERAL
-- que rige Y en el que ya esta en preaviso. La lista de operaciones la compara con el codigo scripts/verificar_tarifas.py, en CI:
-- no son «todos los hechos activos», porque el catalogo tiene alguno que ningun servicio cotiza.
--
-- Desde la condicion 98 una operacion sin tarifa se RECHAZA (antes se leia como gratis). La semilla agrega las que faltan solo en
-- la version 1: si en este ambiente hay otra, hay que publicar una version nueva con ellas ANTES de desplegar.
--
-- SOLO LECTURA. No carga ni propone ningun precio: lo decide una persona y lo publica desde el backoffice, con su preaviso. Lo
-- gratuito tambien se carga, con metodo GRATUITO.
-- Tambien lista lo que se empieza a cobrar: desde que los servicios piden la recarga, el retiro y la compra con el nombre del
-- catalogo, se aplica la tarifa que este cargada. Si alguna no es gratuita, PARAR hasta que una persona mire los valores y los
-- confirme con el codigo que sale en `para_confirmar`. El codigo sale de esos valores: si cambian, deja de servir.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f tarifario_vigente_incompleto.sql
--       psql -X -v ON_ERROR_STOP=1 -v confirmado=<codigo> -f tarifario_vigente_incompleto.sql
-- Devuelve una fila por operacion que falta, una por tarifa y tramo de esas tres y, al final, SEGUIR o PARAR. Tambien PARAR si no
-- hay un unico tarifario que rija. No usa nada del esquema nuevo: se corre antes de aplicarlo.
\if :{?confirmado}
\else
\set confirmado ''
\endif
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un «seguir» falso.
SET LOCAL row_security = off;

SELECT t.version, t.estado, cotizada.hecho AS falta
  FROM catalogo.tarifario t
 CROSS JOIN unnest(ARRAY['APORTE_ACREDITADO', 'COMPRA_A_ALIADO', 'RECARGA_ACREDITADA', 'RETIRO_EJECUTADO']) AS cotizada (hecho)
 WHERE t.codigo = 'GENERAL' AND (t.vigente_hasta IS NULL OR t.vigente_hasta > now())
   AND (t.estado = 'EN_PREAVISO' OR (t.estado = 'VIGENTE' AND t.vigente_desde <= now()))
   AND NOT EXISTS (
     SELECT 1
       FROM tarifas.concepto_tarifa c
       JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id
      WHERE c.tarifario_id = t.id AND c.activo AND h.codigo = cotizada.hecho AND h.activo)
 ORDER BY 1, 3;

-- :ROW_COUNT lo pone psql: cuantas filas dio la consulta de arriba. Si fallo, la transaccion esta cortada y lo que sigue tambien falla.
\set faltan :ROW_COUNT

SELECT t.version, t.estado, h.codigo AS hecho, c.codigo AS concepto, c.orden_aplicacion AS orden, c.metodo_calculo AS metodo,
       r.orden AS tramo, r.monto_base_desde AS desde, r.monto_base_hasta AS hasta,
       COALESCE(r.valor_fijo, c.valor_fijo) AS fijo, COALESCE(r.valor_porcentual, c.valor_porcentual) AS porcentual,
       COALESCE(r.monto_minimo, c.monto_minimo) AS minimo, COALESCE(r.monto_maximo, c.monto_maximo) AS maximo,
       t.moneda_base AS moneda, c.metodo_calculo = 'GRATUITO' AND COALESCE(r.monto_minimo, c.monto_minimo, 0) <= 0 AS gratuita
  FROM catalogo.tarifario t
  JOIN tarifas.concepto_tarifa c ON c.tarifario_id = t.id AND c.activo
  JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id AND h.activo
  LEFT JOIN tarifas.regla_tarifa r ON r.concepto_tarifa_id = c.id
 WHERE t.codigo = 'GENERAL' AND (t.vigente_hasta IS NULL OR t.vigente_hasta > now()) AND t.estado IN ('VIGENTE', 'EN_PREAVISO')
   AND h.codigo IN ('RECARGA_ACREDITADA', 'RETIRO_EJECUTADO', 'COMPRA_A_ALIADO')
 ORDER BY t.version, h.codigo, c.orden_aplicacion, c.codigo, r.orden, r.monto_base_desde, r.id;

SELECT count(*) FILTER (WHERE NOT s.gratuita) AS cobran,
       COALESCE(left(md5(string_agg(s.valores, '|' ORDER BY s.valores)), 12), '-') AS para_confirmar
  FROM (SELECT concat_ws(';', t.version, h.codigo, c.codigo, c.orden_aplicacion, c.metodo_calculo, t.moneda_base,
                         'f' || c.valor_fijo, 'p' || c.valor_porcentual, 'n' || c.monto_minimo, 'x' || c.monto_maximo,
                         't' || r.orden, 'd' || r.monto_base_desde, 'h' || r.monto_base_hasta, 'rf' || r.valor_fijo,
                         'rp' || r.valor_porcentual, 'rn' || r.monto_minimo, 'rx' || r.monto_maximo,
                         'vd' || extract(epoch FROM r.vigente_desde), 'vh' || extract(epoch FROM r.vigente_hasta)) AS valores,
               c.metodo_calculo = 'GRATUITO' AND COALESCE(r.monto_minimo, c.monto_minimo, 0) <= 0 AS gratuita
          FROM catalogo.tarifario t
          JOIN tarifas.concepto_tarifa c ON c.tarifario_id = t.id AND c.activo
          JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id AND h.activo
          LEFT JOIN tarifas.regla_tarifa r ON r.concepto_tarifa_id = c.id
         WHERE t.codigo = 'GENERAL' AND (t.vigente_hasta IS NULL OR t.vigente_hasta > now()) AND t.estado IN ('VIGENTE', 'EN_PREAVISO')
           AND h.codigo IN ('RECARGA_ACREDITADA', 'RETIRO_EJECUTADO', 'COMPRA_A_ALIADO')) s
\gset

SELECT CASE WHEN :faltan = 0 AND count(*) = 1 AND (:cobran = 0 OR :'confirmado' = :'para_confirmar')
            THEN 'SEGUIR' ELSE 'PARAR' END AS resultado,
       count(*) AS tarifarios_que_rigen, :faltan AS faltan, :cobran AS cobran,
       CASE WHEN :cobran > 0 THEN :'para_confirmar' ELSE '' END AS para_confirmar
  FROM catalogo.tarifario
 WHERE codigo = 'GENERAL' AND estado = 'VIGENTE'
   AND vigente_desde <= now() AND (vigente_hasta IS NULL OR vigente_hasta > now());
ROLLBACK;
