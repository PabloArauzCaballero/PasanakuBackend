-- R-PUB-02 / R-PUB-03 · lo gastado por quien anuncia, con 4 decimales y contado desde los cargos.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- Una vista cuesta 4 decimales y se guardaba con 2; y nada escribia lo gastado del mes, asi que el limite mensual no regia.
-- Se corrige UNA vez: la marca es que la columna todavia tenga 2 decimales. En una base nueva no hace nada.
--
-- Quien ya paso un tope queda EN el tope (LEAST): no gasta mas, y no se le perdona ni se le agrega nada. Los cargos
-- (impresion_anuncio, clic_anuncio) no se tocan: de ahi sale la factura. Los que estaban pasados salen por NOTICE, contados.
-- REVERSA: volver a NUMERIC(14,2) pierde decimales; se recalcula igual desde los cargos.

DO $topes$
DECLARE
  v_mes TEXT := to_char(now() AT TIME ZONE 'America/La_Paz', 'YYYY-MM');
  v_campanas INT;
  v_cuentas INT;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                  WHERE table_schema = 'publicidad' AND table_name = 'campana_publicitaria'
                    AND column_name = 'presupuesto_consumido' AND numeric_scale < 4) THEN
    RETURN;
  END IF;
  -- Los cargos llevan politica de fila. Si quien aplica el esquema no los ve todos, esto da ERROR: sin el, la suma daria
  -- de menos y se borraria lo gastado.
  PERFORM set_config('row_security', 'off', true);
  LOCK TABLE publicidad.cuenta_publicitaria, publicidad.campana_publicitaria IN ACCESS EXCLUSIVE MODE;
  ALTER TABLE publicidad.campana_publicitaria ALTER COLUMN presupuesto_consumido TYPE NUMERIC(16,4);
  ALTER TABLE publicidad.cuenta_publicitaria ALTER COLUMN saldo_consumido_mes TYPE NUMERIC(16,4);

  CREATE TEMP TABLE cargo_de_publicidad ON COMMIT DROP AS
    SELECT cj.campana_publicitaria_id AS campana_id, x.costo, x.cuando
      FROM (SELECT anuncio_id, costo, mostrada_en AS cuando FROM publicidad.impresion_anuncio WHERE costo > 0
            UNION ALL
            SELECT i.anuncio_id, cl.costo, cl.clic_en
              FROM publicidad.clic_anuncio cl
              JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
             WHERE cl.costo > 0) x
      JOIN publicidad.anuncio a ON a.id = x.anuncio_id
      JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id;

  SELECT count(*) INTO v_campanas
    FROM publicidad.campana_publicitaria c
   WHERE c.presupuesto_total < (SELECT COALESCE(SUM(g.costo), 0) FROM cargo_de_publicidad g WHERE g.campana_id = c.id);
  UPDATE publicidad.campana_publicitaria c
     SET presupuesto_consumido = LEAST(c.presupuesto_total,
           (SELECT COALESCE(SUM(g.costo), 0) FROM cargo_de_publicidad g WHERE g.campana_id = c.id));

  WITH gastado AS (
    SELECT c.cuenta_publicitaria_id AS cuenta_id, SUM(g.costo) AS monto
      FROM cargo_de_publicidad g
      JOIN publicidad.campana_publicitaria c ON c.id = g.campana_id
     WHERE to_char(g.cuando AT TIME ZONE 'America/La_Paz', 'YYYY-MM') = v_mes
     GROUP BY 1
  ), corregidas AS (
    UPDATE publicidad.cuenta_publicitaria cta
       SET mes_consumido = v_mes, saldo_consumido_mes = LEAST(g.monto, cta.limite_gasto_mensual)
      FROM gastado g
     WHERE g.cuenta_id = cta.id
    RETURNING g.monto > cta.limite_gasto_mensual AS pasada
  )
  SELECT count(*) FILTER (WHERE pasada) INTO v_cuentas FROM corregidas;

  RAISE NOTICE 'R-PUB-02/03: % campanas habian pasado su presupuesto y % cuentas su limite de este mes; quedan en el tope',
    v_campanas, v_cuentas;
END $topes$;
