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
  v_cuantos  INTEGER;
  v_lista    TEXT;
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
  -- Cambia el metodo (no solo la alicuota): lo cobrado y sin facturar quedaria en el libro con una cuenta y en la factura con otra.
  IF COALESCE(v_rige.segun_tipo_calculo, false) <> (v_por_tipo = 'si')
     OR (v_por_tipo = 'si' AND v_rige.tipo_calculo <> v_tipo) THEN
    -- El estado guardado es el de cuando nacio (append-only): lo cobrado sale de los cargos. Lo devuelto entero no se factura mas.
    SELECT count(*), string_agg(format('cobro %s del %s: %s', p.id, p.dia, p.que_hacer), E'\n' ORDER BY p.dia, p.id)
      INTO v_cuantos, v_lista
      FROM (
        SELECT d.id, (d.fecha_devengo AT TIME ZONE 'America/La_Paz')::date AS dia,
               CASE
                 WHEN d.estado NOT IN ('COBRADO', 'COBRADO_PARCIAL')
                      AND NOT EXISTS (SELECT 1 FROM tarifas.cargo_comision k WHERE k.devengo_id = d.id AND k.estado = 'COBRADO')
                   THEN 'todavia no se cobro: se cobra y se factura; si ya es incobrable, lo resuelve Contabilidad'
                 WHEN NOT EXISTS (SELECT 1 FROM tarifas.datos_facturacion x WHERE x.usuario_id = d.usuario_obligado_id)
                   THEN 'cobrado, faltan los datos de facturacion de la persona: que los cargue y se emite la factura'
                 ELSE 'cobrado y con datos: se emite la factura (POST /facturas)'
               END AS que_hacer
          FROM tarifas.devengo_comision d
          JOIN tarifas.concepto_tarifa c ON c.id = d.concepto_tarifa_id
         WHERE d.estado IN ('DEVENGADO', 'COBRADO', 'COBRADO_PARCIAL') AND d.monto_total > 0
           AND (c.gravado_iva OR c.gravado_it)
           AND (d.fecha_devengo AT TIME ZONE 'America/La_Paz')::date < v_desde
           AND NOT EXISTS (SELECT 1 FROM tarifas.factura_electronica f
                            WHERE f.devengo_id = d.id AND f.estado_fiscal <> 'ANULADA')
           AND (SELECT COALESCE(sum(v.monto_devuelto), 0) FROM tarifas.devolucion_comision v
                 WHERE v.devengo_id = d.id AND v.estado = 'EJECUTADA') < d.monto_total
      ) p;
    IF v_cuantos > 0 THEN
      RAISE EXCEPTION 'No se cambia el metodo: hay % cobro(s) sin facturar anteriores al %. No se cambio nada', v_cuantos, v_desde
        USING DETAIL = v_lista;
    END IF;
  END IF;
  UPDATE catalogo.impuesto SET vigente_hasta = v_desde - 1 WHERE id = v_rige.id;
  INSERT INTO catalogo.impuesto
    (codigo, nombre, alicuota, tipo_calculo, segun_tipo_calculo, base_legal, vigente_desde, cuenta_contable_id)
  VALUES (v_codigo, v_rige.nombre, v_alicuota, v_tipo, v_por_tipo = 'si', v_base, v_desde, v_rige.cuenta_contable_id);
END $cambio$;
