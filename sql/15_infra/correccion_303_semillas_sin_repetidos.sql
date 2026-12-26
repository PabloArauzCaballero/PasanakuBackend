-- 303, semillas de tarifas sin repetidos: cada fila repetida termina el dia anterior a la siguiente.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e
-- idempotente. No borra filas ni toca calculos ni asientos: solo pone `vigente_hasta`. Segunda corrida: 0 filas.
-- Si las repetidas no dicen lo mismo, no elige: se detiene y nombra el codigo, para que lo decida una persona.
-- REVERSA: volver a NULL el `vigente_hasta` de las filas que cerro.

DO $correccion_303$
DECLARE
  v_distintos TEXT;
BEGIN
  SELECT string_agg(DISTINCT a.codigo, ', ') INTO v_distintos
    FROM catalogo.impuesto a
    JOIN catalogo.impuesto b ON b.codigo = a.codigo AND b.vigente_desde > a.vigente_desde
     AND (a.vigente_hasta IS NULL OR a.vigente_hasta >= b.vigente_desde)
   WHERE a.alicuota <> b.alicuota OR a.tipo_calculo <> b.tipo_calculo
      OR (b.vigente_hasta IS NOT NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > b.vigente_hasta));
  IF v_distintos IS NOT NULL THEN
    RAISE EXCEPTION 'R-TAR-32: hay filas vigentes a la vez y distintas en catalogo.impuesto (%). Cerrar a mano la que ya no rige y volver a aplicar', v_distintos;
  END IF;

  UPDATE catalogo.impuesto i SET vigente_hasta = s.desde - 1
    FROM (SELECT id, lead(vigente_desde) OVER (PARTITION BY codigo ORDER BY vigente_desde) AS desde
            FROM catalogo.impuesto) s
   WHERE s.id = i.id AND s.desde IS NOT NULL AND (i.vigente_hasta IS NULL OR i.vigente_hasta >= s.desde);

  -- Los umbrales inactivos no los mira ex_umbral_vigencia. Solo se cierran los que dicen lo mismo.
  UPDATE catalogo.umbral_reporte_uif i SET vigente_hasta = s.desde - 1
    FROM (SELECT id, lead(vigente_desde) OVER (PARTITION BY formulario, concepto_operacion, es_acumulado,
                   umbral_usd, ventana_dias_calendario ORDER BY vigente_desde) AS desde
            FROM catalogo.umbral_reporte_uif WHERE NOT activo) s
   WHERE s.id = i.id AND s.desde IS NOT NULL AND (i.vigente_hasta IS NULL OR i.vigente_hasta >= s.desde);
END $correccion_303$;
