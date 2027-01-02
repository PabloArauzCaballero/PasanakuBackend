-- Precondicion SINTETICA (base desechable con las semillas de desarrollo). Dos personas, una restriccion cada una,
-- con todos los disparadores encendidos: cada expediente llega a FIRME antes de restringir, como en el producto.
--   1) INC-DEMO-0001 (sembrado, deuda viva EN_MORA en deuda_participante): se rechaza su descargo y vence el plazo.
--   2) INC-SINT-0002 (sin cobertura del fondo, o sea sin fila de deuda): vence el plazo sin descargo.
-- Una tercera persona queda con una restriccion sin expediente, que la pantalla no debe mostrar.
\set ON_ERROR_STOP on
SET search_path TO garantia, grupos, identidad, aportes, comun, public;
BEGIN;
UPDATE descargo_participante SET estado = 'RECHAZADO', resolucion = 'Descargo sintetico rechazado',
       resuelto_por = (SELECT id FROM usuario WHERE codigo_publico = 'USR000007'), resuelto_en = now() - interval '3 days'
 WHERE registro_id = (SELECT id FROM registro_incumplimiento WHERE codigo_expediente = 'INC-DEMO-0001');

INSERT INTO registro_incumplimiento (codigo_expediente, usuario_id, participante_id, grupo_id, periodo_id, obligacion_id,
       tipo, severidad, estado, origen_deteccion, monto_involucrado, dias_mora_al_detectar, dias_mora_actuales,
       es_reincidencia, numero_reincidencia, afecto_a_la_entrega, detectado_en, monto_recuperado, monto_castigado, version)
SELECT 'INC-SINT-0002', p.usuario_id, p.id, p.grupo_id, o.periodo_id, o.id, 'APORTE_IMPAGO', 'MODERADA', 'NOTIFICADO',
       'AUTOMATICO_VENCIMIENTO', 320.00, 4, 8, false, 1, false, now() - interval '4 days', 0, 0, 0
  FROM obligacion_aporte o JOIN participante p ON p.id = o.participante_id
  JOIN usuario u ON u.id = p.usuario_id JOIN periodo pe ON pe.id = o.periodo_id JOIN grupo g ON g.id = p.grupo_id
 WHERE g.codigo_publico = 'GRP-DEMO-01' AND u.codigo_publico = 'USR000002' AND pe.numero = 3;

INSERT INTO constancia_aviso_expediente (registro_id, tipo, guardado_en, limite, evento_id, registrada_en)
SELECT id, CASE codigo_expediente WHEN 'INC-DEMO-0001' THEN 'DESCARGO_RESUELTO' ELSE 'DESCARGO_HABILITADO' END,
       now() - interval '3 days', now() - interval '1 day', gen_random_uuid(), now() - interval '3 days'
  FROM registro_incumplimiento WHERE codigo_expediente IN ('INC-DEMO-0001', 'INC-SINT-0002');

INSERT INTO lista_restriccion_interna (usuario_id, registro_origen_id, motivo, nivel_restriccion, incluido_en)
SELECT usuario_id, id, 'Precondicion sintetica ' || right(codigo_expediente, 1), 'LIMITADO',
       now() - (right(codigo_expediente, 1) || ' hours')::interval
  FROM registro_incumplimiento WHERE codigo_expediente IN ('INC-DEMO-0001', 'INC-SINT-0002');

INSERT INTO lista_restriccion_interna (usuario_id, motivo, nivel_restriccion, incluido_en)
SELECT id, 'Precondicion sintetica sin expediente', 'OBSERVACION', now() - interval '1 hour'
  FROM usuario WHERE codigo_publico = 'USR000003';
COMMIT;
