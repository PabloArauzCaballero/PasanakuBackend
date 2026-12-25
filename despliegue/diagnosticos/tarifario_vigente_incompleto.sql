-- Consulta previa al despliegue (condicion 98): toda operacion que un servicio cotiza tiene su tarifa en el tarifario GENERAL
-- que rige Y en el que ya esta en preaviso. La lista de operaciones la compara con el codigo scripts/verificar_tarifas.py, en CI:
-- no son «todos los hechos activos», porque el catalogo tiene alguno que ningun servicio cotiza.
--
-- Desde la condicion 98 una operacion sin tarifa se RECHAZA (antes se leia como gratis). La semilla agrega las que faltan solo en
-- la version 1: si en este ambiente hay otra, hay que publicar una version nueva con ellas ANTES de desplegar.
--
-- SOLO LECTURA. No carga ni propone ningun precio: lo decide una persona y lo publica desde el backoffice, con su preaviso. Lo
-- gratuito tambien se carga, con metodo GRATUITO.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f tarifario_vigente_incompleto.sql
-- Devuelve una fila por operacion que falta y, al final, SEGUIR o PARAR. Tambien PARAR si no hay un unico tarifario que rija.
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

-- :ROW_COUNT lo pone psql: cuantas filas dio la consulta de arriba. Si esa fallo, la transaccion esta cortada y esta tambien falla.
SELECT CASE WHEN :ROW_COUNT = 0 AND count(*) = 1 THEN 'SEGUIR' ELSE 'PARAR' END AS resultado,
       count(*) AS tarifarios_que_rigen
  FROM catalogo.tarifario
 WHERE codigo = 'GENERAL' AND estado = 'VIGENTE'
   AND vigente_desde <= now() AND (vigente_hasta IS NULL OR vigente_hasta > now());
ROLLBACK;
