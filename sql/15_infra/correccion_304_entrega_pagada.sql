-- Condicion 304 · las entregas pagadas de antes toman la fecha y el monto de su orden ACREDITADA.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e idempotente.
-- Copia lo que el proveedor confirmo, el mismo importe que fue al asiento; no calcula nada. Solo toca la que no tiene
-- ninguno de los dos datos. La que no tiene un pago confirmado queda como estaba y sale contada. Segunda corrida: 0 filas.
-- REVERSA: no hace falta; la orden acreditada conserva los dos datos.

DO $correccion_304$
DECLARE
  v_completadas INT;
  v_sin_dato INT;
BEGIN
  UPDATE entregas.entrega_fondo e
     SET fecha_entrega = o.acreditada_en, monto_efectivamente_entregado = o.monto
    FROM entregas.orden_desembolso o
   WHERE o.entrega_id = e.id AND o.estado = 'ACREDITADA' AND o.acreditada_en IS NOT NULL AND o.moneda = e.moneda
     AND e.estado IN ('ENTREGADA', 'CONFIRMADA')
     AND e.fecha_entrega IS NULL AND e.monto_efectivamente_entregado = 0;
  GET DIAGNOSTICS v_completadas = ROW_COUNT;

  SELECT count(*) INTO v_sin_dato
    FROM entregas.entrega_fondo e
   WHERE e.estado IN ('ENTREGADA', 'CONFIRMADA')
     AND (e.fecha_entrega IS NULL OR e.monto_efectivamente_entregado = 0);

  RAISE NOTICE 'Condicion 304: % entregas pagadas completadas y % sin un pago confirmado que copiar', v_completadas, v_sin_dato;
END $correccion_304$;
