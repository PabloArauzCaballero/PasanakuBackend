-- Cambia la alicuota o el metodo de un impuesto desde una fecha futura (condicion 155). Los pasos: cambiar-un-impuesto.md.
-- Cierra la version que rige el dia anterior e inserta la nueva: no pisa ni borra ninguna. Ninguna semilla lo corre.
-- Repetirlo con los mismos datos no hace nada; con otros datos para la misma fecha, se detiene.
DO $cambio$
DECLARE
  v_codigo   TEXT    := current_setting('cambio.codigo');
  v_alicuota NUMERIC := current_setting('cambio.alicuota');
  v_tipo     TEXT    := current_setting('cambio.tipo_calculo');
  v_por_tipo TEXT    := current_setting('cambio.por_tipo');
  v_base     TEXT    := current_setting('cambio.base_legal');
  v_desde    DATE    := current_setting('cambio.desde');
  v_rige     catalogo.impuesto%ROWTYPE;
BEGIN
  IF v_por_tipo NOT IN ('si', 'no') THEN
    RAISE EXCEPTION 'cambio.por_tipo es «si» (manda tipo_calculo) o «no» (la cuenta de siempre)';
  END IF;
  IF v_alicuota < 0 OR v_alicuota >= 1 THEN
    RAISE EXCEPTION 'La alicuota es una fraccion: 0.13 es 13 %%';
  END IF;
  IF trim(v_base) = '' THEN
    RAISE EXCEPTION 'Falta la norma que respalda el cambio (cambio.base_legal)';
  END IF;
  IF v_desde <= (now() AT TIME ZONE 'America/La_Paz')::date THEN
    RAISE EXCEPTION 'El cambio rige desde manana en adelante: lo ya cotizado y facturado no se recalcula';
  END IF;
  LOCK TABLE catalogo.impuesto IN SHARE ROW EXCLUSIVE MODE;
  IF EXISTS (SELECT 1 FROM catalogo.impuesto
              WHERE codigo = v_codigo AND vigente_desde = v_desde AND alicuota = v_alicuota AND tipo_calculo = v_tipo
                AND COALESCE(segun_tipo_calculo, false) = (v_por_tipo = 'si')) THEN
    RAISE NOTICE 'Ya estaba aplicado: no se cambio nada';
    RETURN;
  END IF;
  IF EXISTS (SELECT 1 FROM catalogo.impuesto WHERE codigo = v_codigo AND vigente_desde >= v_desde) THEN
    RAISE EXCEPTION 'Ya hay una version de % desde % o despues: no se cambio nada', v_codigo, v_desde;
  END IF;
  SELECT * INTO v_rige FROM catalogo.impuesto
   WHERE codigo = v_codigo AND (vigente_hasta IS NULL OR vigente_hasta >= v_desde - 1)
   ORDER BY vigente_desde DESC LIMIT 1;
  IF NOT FOUND THEN
    RAISE EXCEPTION 'No hay una version de % que rija hasta esa fecha: no se cambio nada', v_codigo;
  END IF;
  UPDATE catalogo.impuesto SET vigente_hasta = v_desde - 1 WHERE id = v_rige.id;
  INSERT INTO catalogo.impuesto
    (codigo, nombre, alicuota, tipo_calculo, segun_tipo_calculo, base_legal, vigente_desde, cuenta_contable_id)
  VALUES (v_codigo, v_rige.nombre, v_alicuota, v_tipo, v_por_tipo = 'si', v_base, v_desde, v_rige.cuenta_contable_id);
END $cambio$;
