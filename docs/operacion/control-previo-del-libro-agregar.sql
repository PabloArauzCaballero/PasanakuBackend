-- Control previo del libro (R-CTB-19) · agrega el asiento de las operaciones de billetera anteriores a la
-- regla que no lo tienen, y el de sus reversos: transferencias, compras a un aliado sin un negocio detras y, cuando Contabilidad
-- haya definido la cuenta de lo invertido y la billetera de custodia la declare, inversiones y rescates.
--
-- Uso:    psql -X -v ON_ERROR_STOP=1 -f docs/operacion/control-previo-del-libro-agregar.sql
-- Cuando: con la version nueva desplegada y antes de cerrar ningun dia.
-- Rol:    el administrador de la base. Si la politica de fila le esconde billeteras, corta con error.
--
-- Solo agrega: ni UPDATE ni DELETE sobre el libro. Todo o nada. Repetirlo no agrega nada: cada operacion tiene un solo
-- asiento propio y cada asiento un solo contra-asiento.
-- Mientras corre, las operaciones que asientan en esas cuentas esperan: en produccion va en un horario sin movimiento.
-- La fecha es la de hoy, el dia en que se registra; la glosa dice que operacion es y de que dia fue. Ningun dia pasado se
-- reabre ni cambia.
-- Las cuentas del plan son las que usa el servicio. Si el despliegue las cambio, se dicen antes, en la misma sesion:
--   SET aportaya.saldo_usuarios_bob = '2.1.01';  SET aportaya.saldo_grupos_bob = '2.1.02';
-- Salida: cuantos asientos agrego y cuantos quedan sin asiento (0). Sin importes ni datos de personas.
\pset pager off
BEGIN;
SET LOCAL row_security = off;
SET LOCAL lock_timeout = '10s';

DO $agregar$
DECLARE
  v_mov RECORD;
  v_pata RECORD;
  v_raiz RECORD;
  v_previo UUID;
  v_asiento UUID;
  v_codigo TEXT;
  v_cuenta UUID;
  v_glosa TEXT;
  v_agregados INTEGER := 0;
  v_quedan INTEGER := 0;
BEGIN
  -- De a uno: dos corridas a la vez no agregan dos veces.
  PERFORM pg_advisory_xact_lock(hashtextextended('control-previo-del-libro', 0));

  FOR v_mov IN
    WITH RECURSIVE cadena AS (
      SELECT t.id, t.id AS raiz, 0 AS nivel, t.secuencia, t.asiento_contable_id
        FROM nucleo_financiero.transaccion_billetera t
       WHERE (t.tipo IN ('TRANSFERENCIA_P2P', 'COMPRA_A_ALIADO')
              -- Las de inversion, solo cuando su custodia ya declara la cuenta que define Contabilidad.
              OR (t.tipo IN ('INVERSION', 'RESCATE_INVERSION') AND EXISTS (
                    SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                      JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                     WHERE m.transaccion_id = t.id AND c.tipo = 'CUSTODIA_INVERSION' AND c.cuenta_contable_id IS NOT NULL)))
         AND t.estado IN ('APLICADA', 'REVERSADA')
         -- La venta de un negocio la asienta su propio aviso: agregarla aca la duplicaria.
         AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                           JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                          WHERE m.transaccion_id = t.id AND c.tipo = 'SOCIO_COMERCIAL')
      UNION ALL
      SELECT r.id, c.raiz, c.nivel + 1, r.secuencia, r.asiento_contable_id
        FROM cadena c JOIN nucleo_financiero.transaccion_billetera r
          ON r.origen_id = c.id AND r.tipo = 'REVERSO' AND r.estado IN ('APLICADA', 'REVERSADA')
    )
    SELECT * FROM cadena ORDER BY secuencia, nivel
  LOOP
    CONTINUE WHEN v_mov.asiento_contable_id IS NOT NULL;

    SELECT t.moneda, t.monto_total, t.ocurrida_en INTO v_raiz
      FROM nucleo_financiero.transaccion_billetera t WHERE t.id = v_mov.raiz;

    IF v_mov.nivel = 0 THEN
      CONTINUE WHEN EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a
                             WHERE a.origen_tipo = 'BILLETERA' AND a.origen_id = v_mov.id AND a.asiento_reversa_id IS NULL);
      v_glosa := 'Regularizacion: operacion de billetera, transaccion ' || v_mov.id || ', del '
                 || to_char(v_raiz.ocurrida_en AT TIME ZONE 'America/La_Paz', 'YYYY-MM-DD');
      INSERT INTO nucleo_financiero.asiento_contable (fecha, glosa, origen_tipo, origen_id, grupo_id, estado)
      SELECT now(), v_glosa, 'BILLETERA', v_mov.id,
             (SELECT c.grupo_id FROM nucleo_financiero.movimiento_billetera m
                JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
               WHERE m.transaccion_id = v_mov.id AND c.grupo_id IS NOT NULL LIMIT 1),
             'CONFIRMADO'
      RETURNING id INTO v_asiento;

      FOR v_pata IN
        SELECT m.sentido, m.monto, c.tipo, c.cuenta_contable_id
          FROM nucleo_financiero.movimiento_billetera m
          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
         WHERE m.transaccion_id = v_mov.id ORDER BY m.orden
      LOOP
        v_codigo := CASE
          WHEN v_pata.tipo = 'USUARIO' THEN COALESCE(
            NULLIF(current_setting('aportaya.saldo_usuarios_' || lower(v_raiz.moneda), true), ''),
            CASE v_raiz.moneda WHEN 'BOB' THEN '2.1.01' END)
          WHEN v_pata.tipo = 'GRUPO' THEN COALESCE(
            NULLIF(current_setting('aportaya.saldo_grupos_' || lower(v_raiz.moneda), true), ''),
            CASE v_raiz.moneda WHEN 'BOB' THEN '2.1.02' END)
        END;
        v_cuenta := v_pata.cuenta_contable_id;
        IF v_codigo IS NOT NULL THEN
          SELECT id INTO v_cuenta FROM nucleo_financiero.cuenta_contable WHERE codigo = v_codigo;
        END IF;
        IF v_cuenta IS NULL THEN
          RAISE EXCEPTION 'Sin cuenta del plan para una billetera % en %: no se agrega ninguno', v_pata.tipo, v_raiz.moneda;
        END IF;
        INSERT INTO nucleo_financiero.movimiento_contable (asiento_id, cuenta_id, debe, haber, moneda, descripcion)
        VALUES (v_asiento, v_cuenta,
                CASE v_pata.sentido WHEN 'DEBITO' THEN v_pata.monto ELSE 0 END,
                CASE v_pata.sentido WHEN 'CREDITO' THEN v_pata.monto ELSE 0 END,
                v_raiz.moneda, left(v_glosa, 160));
      END LOOP;
      IF (SELECT sum(debe) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = v_asiento)
         IS DISTINCT FROM v_raiz.monto_total THEN
        RAISE EXCEPTION 'Una operacion no coincide con sus movimientos: no se agrega ninguno';
      END IF;
    ELSE
      -- El asiento que este reverso deshace: el ultimo de la cadena hasta su nivel.
      SELECT id INTO v_previo FROM nucleo_financiero.asiento_contable
       WHERE origen_tipo = 'BILLETERA' AND origen_id = v_mov.raiz
       ORDER BY numero OFFSET v_mov.nivel - 1 LIMIT 1;
      IF v_previo IS NULL THEN
        RAISE EXCEPTION 'Un reverso no encuentra el asiento que deshace: no se agrega ninguno';
      END IF;
      CONTINUE WHEN EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id = v_previo);
      INSERT INTO nucleo_financiero.asiento_contable
             (fecha, glosa, origen_tipo, origen_id, grupo_id, estado, asiento_reversa_id)
      SELECT now(), 'Regularizacion: reverso ' || v_mov.id || ' de la transaccion ' || v_mov.raiz,
             origen_tipo, origen_id, grupo_id, 'REVERSADO', id
        FROM nucleo_financiero.asiento_contable WHERE id = v_previo
      RETURNING id INTO v_asiento;
      INSERT INTO nucleo_financiero.movimiento_contable (asiento_id, cuenta_id, debe, haber, moneda, descripcion)
      SELECT v_asiento, cuenta_id, haber, debe, moneda, 'Regularizacion: reverso ' || v_mov.id
        FROM nucleo_financiero.movimiento_contable WHERE asiento_id = v_previo;
    END IF;
    v_agregados := v_agregados + 1;
  END LOOP;

  SELECT count(*) INTO v_quedan FROM nucleo_financiero.transaccion_billetera t
   WHERE (t.tipo IN ('TRANSFERENCIA_P2P', 'COMPRA_A_ALIADO')
              -- Las de inversion, solo cuando su custodia ya declara la cuenta que define Contabilidad.
              OR (t.tipo IN ('INVERSION', 'RESCATE_INVERSION') AND EXISTS (
                    SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                      JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                     WHERE m.transaccion_id = t.id AND c.tipo = 'CUSTODIA_INVERSION' AND c.cuenta_contable_id IS NOT NULL)))
         AND t.estado IN ('APLICADA', 'REVERSADA')
     AND t.asiento_contable_id IS NULL
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.movimiento_billetera m
                       JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                      WHERE m.transaccion_id = t.id AND c.tipo = 'SOCIO_COMERCIAL')
     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.asiento_contable a
                      WHERE a.origen_tipo = 'BILLETERA' AND a.origen_id = t.id AND a.asiento_reversa_id IS NULL);
  IF v_quedan <> 0 THEN
    RAISE EXCEPTION 'Quedaron % operaciones sin asiento: no se agrega ninguno', v_quedan;
  END IF;
  RAISE NOTICE 'agregados: %, quedan sin asiento: %', v_agregados, v_quedan;
END
$agregar$;

COMMIT;
