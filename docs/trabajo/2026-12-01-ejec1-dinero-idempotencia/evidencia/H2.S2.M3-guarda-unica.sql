-- H2.S2.M3 · la base rechaza la segunda fila con la misma clave (23505), tabla por tabla.
-- Aisla el indice unico: session_replication_role=replica apaga las FK y los triggers (no los UNIQUE),
-- asi no hacen falta padres reales. Cada caso corre en su propia transaccion y se deshace.
\set ON_ERROR_STOP off
\set VERBOSITY verbose
BEGIN; SET LOCAL session_replication_role = replica;
INSERT INTO tarifas.devolucion_comision (devengo_id, autorizada_por, motivo, detalle, monto_devuelto, forma, estado, clave_idempotencia)
VALUES ('00000000-0000-4000-8000-00000000d001', gen_random_uuid(), 'RECLAMO_PROCEDENTE', 'x', 1.00, 'ABONO_BILLETERA', 'EJECUTADA', 'k-1');
INSERT INTO tarifas.devolucion_comision (devengo_id, autorizada_por, motivo, detalle, monto_devuelto, forma, estado, clave_idempotencia)
VALUES ('00000000-0000-4000-8000-00000000d001', gen_random_uuid(), 'RECLAMO_PROCEDENTE', 'x', 1.00, 'ABONO_BILLETERA', 'EJECUTADA', 'k-1');
ROLLBACK;
BEGIN; SET LOCAL session_replication_role = replica;
INSERT INTO garantia.movimiento_fondo (fondo_id, tipo, monto, referencia_tipo, referencia_id, descripcion, fecha, clave_idempotencia)
VALUES ('00000000-0000-4000-8000-00000000f001', 'RECARGO_MORA', 1.00, 'TRANSACCION_BILLETERA', gen_random_uuid(), 'x', now(), 'k-1');
INSERT INTO garantia.movimiento_fondo (fondo_id, tipo, monto, referencia_tipo, referencia_id, descripcion, fecha, clave_idempotencia)
VALUES ('00000000-0000-4000-8000-00000000f001', 'RECARGO_MORA', 1.00, 'TRANSACCION_BILLETERA', gen_random_uuid(), 'x', now(), 'k-1');
ROLLBACK;
BEGIN; SET LOCAL session_replication_role = replica;
INSERT INTO garantia.abono_recuperacion (deuda_id, monto, origen, aplicado_a_capital, aplicado_a_recargos, saldo_resultante, fecha, clave_idempotencia)
SELECT '00000000-0000-4000-8000-00000000a001', 1.00, (regexp_match(pg_get_constraintdef(oid), '''([A-Z_]+)'''))[1], 1.00, 0, 0, now(), 'k-1'
  FROM pg_constraint WHERE conname = 'ck_abono_recuperacion_origen';
INSERT INTO garantia.abono_recuperacion (deuda_id, monto, origen, aplicado_a_capital, aplicado_a_recargos, saldo_resultante, fecha, clave_idempotencia)
SELECT '00000000-0000-4000-8000-00000000a001', 1.00, (regexp_match(pg_get_constraintdef(oid), '''([A-Z_]+)'''))[1], 1.00, 0, 0, now(), 'k-1'
  FROM pg_constraint WHERE conname = 'ck_abono_recuperacion_origen';
ROLLBACK;
BEGIN; SET LOCAL session_replication_role = replica;
INSERT INTO entregas.deduccion_entrega (entrega_id, tipo, descripcion, monto, clave_idempotencia)
VALUES ('00000000-0000-4000-8000-00000000e001', 'COSTO_TRANSFERENCIA', 'x', 1.00, 'k-1');
INSERT INTO entregas.deduccion_entrega (entrega_id, tipo, descripcion, monto, clave_idempotencia)
VALUES ('00000000-0000-4000-8000-00000000e001', 'COSTO_TRANSFERENCIA', 'x', 1.00, 'k-1');
ROLLBACK;
-- Control: con clave NULL (filas de antes / semillas) no hay unicidad que aplique.
BEGIN; SET LOCAL session_replication_role = replica;
INSERT INTO entregas.deduccion_entrega (entrega_id, tipo, descripcion, monto)
VALUES ('00000000-0000-4000-8000-00000000e002', 'COSTO_TRANSFERENCIA', 'x', 1.00), ('00000000-0000-4000-8000-00000000e002', 'COSTO_TRANSFERENCIA', 'x', 1.00);
ROLLBACK;
