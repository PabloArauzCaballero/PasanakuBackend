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

-- R10-18 · las ordenes de desembolso VIVAS (CREADA, ENVIADA_A_PROVEEDOR, EN_PROCESO) hacia una cuenta que ya
-- no esta VERIFICADA con referencia del verificador quedan RETENIDA: ni se acreditan ni se reintentan (el
-- trigger de R-DES-02 tambien lo impide). Por orden: una fila de rastro en comun.bitacora_evento y una
-- incidencia del sistema para que una persona la resuelva (anulacion con cuatro ojos o recupero). El conteo
-- sale por NOTICE. Segunda corrida: 0 (ya no quedan vivas hacia esas cuentas).
-- REVERSA: no se reactiva a mano; se anula (POST /desembolsos/{ordenId}/anulacion) y se emite otra orden
-- hacia una cuenta apta.
DO $r1018$
DECLARE v_retenidas INT;
BEGIN
  WITH afectadas AS (
    SELECT o.id, o.entrega_id, o.estado AS anterior
      FROM entregas.orden_desembolso o
      JOIN entregas.cuenta_bancaria_beneficiario c ON c.id = o.cuenta_destino_id
     WHERE o.estado IN ('CREADA', 'ENVIADA_A_PROVEEDOR', 'EN_PROCESO')
       AND (c.estado_verificacion IS DISTINCT FROM 'VERIFICADA' OR c.verificacion_ref IS NULL)
       FOR UPDATE OF o
  ), retenidas AS (
    UPDATE entregas.orden_desembolso o SET estado = 'RETENIDA'
      FROM afectadas a WHERE o.id = a.id
    RETURNING o.id
  ), rastro AS (
    INSERT INTO comun.bitacora_evento
        (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados,
         motivo, fecha_hora)
    SELECT 'orden_desembolso', a.id, 'CAMBIO_ESTADO', 'MIGRACION', gen_random_uuid(),
           jsonb_build_object('estado', a.anterior), jsonb_build_object('estado', 'RETENIDA'), 'estado',
           'R10-18: orden en vuelo hacia una cuenta destino que ya no esta verificada; queda RETENIDA', now()
      FROM afectadas a JOIN retenidas r ON r.id = a.id
    RETURNING 1
  ), incidencias AS (
    -- SLA SINTETICO (24 h): el mismo valor que aportaya.incidencia-cuenta-destino.sla; lo fija operaciones.
    INSERT INTO entregas.incidencia_entrega
        (entrega_id, tipo, severidad, descripcion, reportada_por, origen, estado, sla_horas, fecha_limite_sla,
         evidencias, abierta_en)
    SELECT a.entrega_id, 'CUENTA_DESTINO_NO_VERIFICADA', 'ALTA',
           'R10-18: la orden de desembolso ' || a.id || ' quedo RETENIDA porque su cuenta destino ya no esta'
           || ' verificada. Anularla (cuatro ojos) y emitir otra hacia una cuenta apta.',
           NULL, 'SISTEMA', 'ABIERTA', 24, now() + interval '24 hours',
           jsonb_build_array(jsonb_build_object('ordenId', a.id)), now()
      FROM afectadas a JOIN retenidas r ON r.id = a.id
    RETURNING 1
  )
  SELECT count(*) INTO v_retenidas FROM retenidas;
  RAISE NOTICE 'R10-18: ordenes de desembolso en vuelo retenidas: %', v_retenidas;
END $r1018$;
SET CONSTRAINTS ALL DEFERRED;
