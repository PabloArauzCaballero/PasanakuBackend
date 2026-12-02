-- R10-14 · cuentas destino autodeclaradas (VERIFICADA sin referencia de verificador) vuelven a PENDIENTE.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e
-- idempotente. Nunca existio un verificador de titularidad, asi que TODA cuenta VERIFICADA sin
-- verificacion_ref la marco su propio titular (CU-18 antes de R10-02). Segunda corrida: 0 filas.
-- Rastro: una fila por cuenta en comun.bitacora_evento (CAMBIO_ESTADO, origen MIGRACION, motivo, fecha).
--
-- REVERSA: no se restituye VERIFICADA a mano. La cuenta vuelve a VERIFICADA solo con el resultado del
-- verificador (P-25); los valores anteriores quedan en bitacora_evento.valor_anterior.

SET CONSTRAINTS ALL IMMEDIATE;
WITH corregidas AS (
  UPDATE entregas.cuenta_bancaria_beneficiario c
     SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
   WHERE c.estado_verificacion = 'VERIFICADA' AND c.verificacion_ref IS NULL
  RETURNING c.id, c.metodo_verificacion
)
INSERT INTO comun.bitacora_evento
    (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados,
     motivo, fecha_hora)
SELECT 'cuenta_bancaria_beneficiario', k.id, 'CAMBIO_ESTADO', 'MIGRACION', gen_random_uuid(),
       jsonb_build_object('estado_verificacion', 'VERIFICADA', 'metodo_verificacion', k.metodo_verificacion),
       jsonb_build_object('estado_verificacion', 'PENDIENTE'),
       'estado_verificacion,verificada_en',
       'R10-14: verificacion autodeclarada por el titular, sin resultado de verificador; vuelve a PENDIENTE',
       now()
  FROM corregidas k;
SET CONSTRAINTS ALL DEFERRED;
