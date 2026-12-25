-- Control previo al despliegue (condicion 98): toda operacion que un servicio cotiza tiene su tarifa en el tarifario GENERAL
-- vigente. La lista de operaciones la compara con el codigo scripts/verificar_tarifas.py, en CI.
--
-- Desde la condicion 98 una operacion sin tarifa se RECHAZA (antes se leia como gratis). La semilla agrega las que faltan solo en
-- la version 1: si en este ambiente rige otra, hay que publicar una version nueva con ellas ANTES de desplegar.
--
-- SOLO LECTURA. No carga ni propone ningun precio: lo decide una persona y lo publica desde el backoffice, con su preaviso. Lo
-- gratuito tambien se carga, con metodo GRATUITO.
-- Uso:  psql -X -v ON_ERROR_STOP=1 -f tarifario_sin_operaciones.sql
-- Termina en 0 si esta completo; en 3, con el nombre de cada operacion que falta, si no. Frenar el despliegue ahi.
BEGIN TRANSACTION READ ONLY;
-- Con un rol al que RLS le esconda filas, falla en vez de responder un «completo» falso.
SET LOCAL row_security = off;

DO $$
DECLARE
  v_vigentes INT;
  v_version  INT;
  v_faltan   TEXT;
BEGIN
  SELECT count(*), max(version) INTO v_vigentes, v_version
    FROM catalogo.tarifario
   WHERE codigo = 'GENERAL' AND estado = 'VIGENTE'
     AND vigente_desde <= now() AND (vigente_hasta IS NULL OR vigente_hasta > now());
  IF v_vigentes <> 1 THEN
    RAISE EXCEPTION 'TARIFARIO: hay % tarifarios GENERAL vigentes y tiene que haber uno', v_vigentes;
  END IF;

  SELECT string_agg(cotizada.hecho, ', ' ORDER BY cotizada.hecho) INTO v_faltan
    FROM unnest(ARRAY['APORTE_ACREDITADO', 'COMPRA_A_ALIADO', 'RECARGA_ACREDITADA', 'RETIRO_EJECUTADO']) AS cotizada (hecho)
   WHERE NOT EXISTS (
     SELECT 1
       FROM tarifas.concepto_tarifa c
       JOIN catalogo.tarifario t ON t.id = c.tarifario_id
       JOIN tarifas.catalogo_hecho_generador h ON h.id = c.hecho_generador_id
      WHERE h.codigo = cotizada.hecho AND h.activo AND c.activo
        AND t.codigo = 'GENERAL' AND t.version = v_version AND t.estado = 'VIGENTE');
  IF v_faltan IS NOT NULL THEN
    RAISE EXCEPTION 'TARIFARIO: a la version % del tarifario GENERAL le falta la tarifa de: %', v_version, v_faltan
      USING HINT = 'Publicar una version nueva con esas operaciones antes de desplegar. Si son gratuitas, con metodo GRATUITO.';
  END IF;
  RAISE NOTICE 'TARIFARIO: la version % tiene la tarifa de todas las operaciones que se cotizan', v_version;
END $$;
ROLLBACK;
