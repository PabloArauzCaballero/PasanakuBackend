-- El motor de umbrales que vivia en la base hasta la etapa 2 (R-UIF-02, R-UIF-03), congelado solo para la prueba de
-- equivalencia CU41EquivalenciaTest. No es parte del esquema.
-- La prueba compara solo operaciones en dólares: la conversión de otra moneda ya no vive en la base (R-UIF-04).
CREATE OR REPLACE FUNCTION fn_fx_a_usd(p_monto NUMERIC, p_moneda CHAR(3), p_fecha DATE,
                                       OUT monto_usd NUMERIC, OUT tipo_cambio NUMERIC) AS $$
BEGIN
  IF p_moneda <> 'USD' THEN RAISE EXCEPTION 'solo dólares'; END IF;
  monto_usd := p_monto; tipo_cambio := 1;
END $$ LANGUAGE plpgsql IMMUTABLE;

-- Titular de la operación: dueño de la cuenta debitada
CREATE OR REPLACE FUNCTION fn_uif_titular(p_transaccion UUID) RETURNS UUID AS $$
DECLARE v_usuario UUID;
BEGIN
  SELECT c.usuario_id INTO v_usuario
    FROM movimiento_billetera m
    JOIN cuenta_billetera c ON c.id = m.cuenta_billetera_id
   WHERE m.transaccion_id = p_transaccion AND c.usuario_id IS NOT NULL
   ORDER BY (m.sentido = 'DEBITO') DESC, m.orden
   LIMIT 1;
  RETURN v_usuario;
END $$ LANGUAGE plpgsql STABLE;

-- R-UIF-03 · acumulado desde el reinicio de la ventana
CREATE OR REPLACE FUNCTION fn_uif_acumulado(
    p_usuario UUID, p_umbral UUID, p_fecha DATE, p_secuencia BIGINT,
    OUT monto NUMERIC, OUT desde DATE, OUT inicio_id UUID) AS $$
DECLARE v_u RECORD; v_ultima BIGINT; v_dia DATE; v_inicio DATE;
BEGIN
  SELECT * INTO v_u FROM umbral_reporte_uif WHERE id = p_umbral;
  -- El corte de la ventana, en este único lugar: cuenta toda operación posterior a la última que alcanzó el umbral,
  -- aunque sea del mismo día o del mismo instante. La secuencia del libro es el orden de las operaciones: cada una entra
  -- en una sola acumulación y ninguna queda afuera.
  SELECT t.secuencia, t.ocurrida_en::date INTO v_ultima, v_dia
    FROM registro_operacion_relevante r
    JOIN transaccion_billetera t ON t.id = r.transaccion_id
   WHERE r.usuario_id = p_usuario AND r.umbral_reporte_id = p_umbral AND t.secuencia < p_secuencia
   ORDER BY t.secuencia DESC LIMIT 1;
  v_inicio := p_fecha - (v_u.ventana_dias_calendario - 1);
  -- Lo que se informa como comienzo; lo que decide qué suma es la secuencia, aunque la operación traiga fecha anterior.
  desde := least(greatest(v_dia, v_inicio), p_fecha);
  -- `inicio_id` es la PRIMERA operación de la ventana en el tiempo, que es lo
  -- que el formulario tiene que citar. No se puede resolver con un agregado
  -- sobre el UUID: PostgreSQL no define min() para uuid —el error delató el
  -- problema— y aunque lo definiera, el UUID menor no es el más antiguo.
  -- Parte de los movimientos de la persona y no de las operaciones de la plataforma: el costo no crece con las ajenas.
  -- Los MATERIALIZED fijan ese orden; el titular, que es lo caro, se pregunta solo por las de su ventana.
  WITH suyas AS MATERIALIZED (
    SELECT DISTINCT m.transaccion_id
      FROM cuenta_billetera c JOIN movimiento_billetera m ON m.cuenta_billetera_id = c.id
     WHERE c.usuario_id = p_usuario
  ), en_ventana AS MATERIALIZED (
    SELECT t.id, t.ocurrida_en, t.secuencia, t.monto_total, t.moneda
      FROM suyas s JOIN transaccion_billetera t ON t.id = s.transaccion_id
     WHERE t.estado = 'APLICADA'
       AND fn_uif_concepto(t.tipo) = v_u.concepto_operacion
       AND t.secuencia > COALESCE(v_ultima, 0) AND t.secuencia <= p_secuencia
       AND t.ocurrida_en::date BETWEEN v_inicio AND p_fecha
  )
  SELECT COALESCE(sum(x.usd), 0), (array_agg(x.id ORDER BY x.ocurrida_en, x.secuencia))[1]
    INTO monto, inicio_id
    FROM (SELECT v.id, v.ocurrida_en, v.secuencia,
                 (fn_fx_a_usd(v.monto_total, v.moneda, v.ocurrida_en::date)).monto_usd AS usd
            FROM en_ventana v
           WHERE fn_uif_titular(v.id) = p_usuario) x;
END $$ LANGUAGE plpgsql STABLE;

-- R-UIF-02 · registra la operación relevante en la misma transacción del hecho
CREATE OR REPLACE FUNCTION fn_uif_registrar_operacion(p_transaccion UUID)
RETURNS INTEGER AS $$
DECLARE
  v_tx RECORD; v_u RECORD; v_usuario UUID;
  v_usd NUMERIC; v_tc NUMERIC; v_acum NUMERIC; v_desde DATE; v_inicio UUID;
  v_creados INTEGER := 0; v_filas INTEGER;
BEGIN
  SELECT * INTO v_tx FROM transaccion_billetera WHERE id = p_transaccion;
  IF v_tx.estado <> 'APLICADA' THEN RETURN 0; END IF;

  v_usuario := fn_uif_titular(p_transaccion);
  IF v_usuario IS NULL THEN RETURN 0; END IF;   -- operativa propia: exenta

  -- Dos operaciones simultáneas se ven entre sí porque la cadena de hash del libro las confirma de a una.

  SELECT monto_usd, tipo_cambio INTO v_usd, v_tc
    FROM fn_fx_a_usd(v_tx.monto_total, v_tx.moneda, v_tx.ocurrida_en::date);

  FOR v_u IN
      SELECT * FROM umbral_reporte_uif
       WHERE activo
         AND concepto_operacion = fn_uif_concepto(v_tx.tipo)
         AND vigente_desde <= v_tx.ocurrida_en::date
         AND (vigente_hasta IS NULL OR vigente_hasta >= v_tx.ocurrida_en::date)
  LOOP
    IF v_u.es_acumulado THEN
      SELECT monto, desde, inicio_id INTO v_acum, v_desde, v_inicio
        FROM fn_uif_acumulado(v_usuario, v_u.id, v_tx.ocurrida_en::date, v_tx.secuencia);
    ELSE
      v_acum := v_usd; v_desde := NULL; v_inicio := NULL;
    END IF;

    CONTINUE WHEN v_acum < v_u.umbral_usd;

    -- La ventana empieza en la operación posterior a la última que superó el umbral (R.A. UIF/050/2026, arts. 52 y 53):
    -- se cita ese registro, que es a lo que apunta operacion_inicio_ventana_id. Vacío si es la primera ventana.
    IF v_u.es_acumulado THEN
      SELECT r.id INTO v_inicio FROM registro_operacion_relevante r
        JOIN transaccion_billetera t ON t.id = r.transaccion_id
       WHERE r.usuario_id = v_usuario AND r.umbral_reporte_id = v_u.id AND t.secuencia < v_tx.secuencia
       ORDER BY t.secuencia DESC LIMIT 1;
    END IF;

    -- La operación no se frena por alcanzar un umbral (CU-10 5a, CU-12 4a). El formulario que exige declaración nace
    -- con el motivo por el que todavía no la tiene (art. 52 par. II y CU-41 5a) y Cumplimiento lo ve pendiente.
    INSERT INTO registro_operacion_relevante (
        usuario_id, transaccion_id, umbral_reporte_id, operacion_inicio_ventana_id,
        formulario, concepto_operacion, es_acumulada, ventana_desde, ventana_hasta,
        monto, moneda, monto_acumulado_ventana, tipo_cambio_aplicado,
        monto_equivalente_usd, umbral_aplicado_usd, exento, motivo_exencion,
        periodo_remision, fecha_operacion, registrada_en)
    VALUES (
        v_usuario, p_transaccion, v_u.id, v_inicio,
        v_u.formulario, v_u.concepto_operacion, v_u.es_acumulado,
        v_desde, CASE WHEN v_u.es_acumulado THEN v_tx.ocurrida_en::date END,
        v_tx.monto_total, v_tx.moneda, v_acum, v_tc,
        v_usd, v_u.umbral_usd, FALSE,
        CASE WHEN v_u.formulario = 'PCC-01'
             THEN 'Declaracion de origen y destino pendiente (art. 52 par. II)' END,
        to_char(v_tx.ocurrida_en, 'YYYY-MM'), v_tx.ocurrida_en, now())
    ON CONFLICT (transaccion_id, umbral_reporte_id) DO NOTHING;

    GET DIAGNOSTICS v_filas = ROW_COUNT;
    v_creados := v_creados + v_filas;
  END LOOP;
  RETURN v_creados;
END $$ LANGUAGE plpgsql;

-- El motor se invoca al aplicar la transacción, cuando ya existen sus movimientos
CREATE OR REPLACE FUNCTION fn_uif_disparar_registro() RETURNS trigger AS $$
BEGIN
  PERFORM fn_uif_registrar_operacion(NEW.transaccion_id);
  RETURN NULL;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_movimiento_umbrales_uif ON movimiento_billetera;
CREATE CONSTRAINT TRIGGER tg_movimiento_umbrales_uif
  AFTER INSERT ON movimiento_billetera
  DEFERRABLE INITIALLY DEFERRED
  FOR EACH ROW EXECUTE FUNCTION fn_uif_disparar_registro();

