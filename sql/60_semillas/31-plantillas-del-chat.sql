-- Chat del marketplace (Ola 3, lote L2, CU-153): el aviso push de mensaje nuevo. Sin texto del mensaje ni nombre de quien lo manda (C4): el aviso solo dice que hay un mensaje y abre la bandeja de conversaciones.
-- GENERADO desde infra/seeders/minimos/31-plantillas-del-chat.json — no editar a mano.

-- Un mensaje nuevo en una conversacion del marketplace. No es marketing ni seguridad: la persona lo puede silenciar (por conversacion en conversaciones, o por categoria aca).
INSERT INTO evento_notificable (tipo, descripcion, categoria, es_obligatorio, prioridad, es_transaccional, permite_agrupacion, ventana_deduplicacion_min, canales_permitidos, cadena_respaldo, activo) VALUES
  ('CHAT_MENSAJE_NUEVO', 'Llego un mensaje nuevo en una conversacion del marketplace', 'SOPORTE', FALSE, 'NORMAL', FALSE, TRUE, 0, 'IN_APP,PUSH', 'PUSH', TRUE)
ON CONFLICT (tipo) DO NOTHING;

-- PUSH sin proveedor de plantillas (id_plantilla_proveedor nulo, como TICKET_ACTUALIZADO_PUSH): APROBADA porque el texto es fijo y no lleva datos de nadie.
INSERT INTO plantilla_mensaje (codigo, evento_id, canal, descripcion, categoria_proveedor, estado_aprobacion, id_plantilla_proveedor, activa) VALUES
  ('CHAT_MENSAJE_NUEVO_PUSH', (SELECT id FROM evento_notificable WHERE tipo = 'CHAT_MENSAJE_NUEVO'), 'PUSH', 'Mensaje nuevo en el chat (sin contenido)', 'UTILITY', 'APROBADA', NULL, TRUE),
  ('CHAT_MENSAJE_NUEVO_IN_APP', (SELECT id FROM evento_notificable WHERE tipo = 'CHAT_MENSAJE_NUEVO'), 'IN_APP', 'Mensaje nuevo en el chat (sin contenido)', 'UTILITY', 'APROBADA', NULL, TRUE)
ON CONFLICT (codigo) DO NOTHING;

-- Texto fijo, sin variables: ni el texto del mensaje ni el nombre de quien escribe (C4).
INSERT INTO version_plantilla (plantilla_id, version, idioma, asunto, cuerpo, variables, botones, url_encabezado_media, vigente_desde, vigente_hasta) VALUES
  ((SELECT id FROM plantilla_mensaje WHERE codigo = 'CHAT_MENSAJE_NUEVO_PUSH'), 1, 'es-BO', 'Tenés un mensaje nuevo', 'Tenés un mensaje nuevo en tus conversaciones de AportaYa.', '{}'::jsonb, '[{"tipo": "APP", "texto": "Ver mensajes", "ruta": "/conversaciones"}]'::jsonb, NULL, '2026-12-05T00:00:00-04:00', NULL),
  ((SELECT id FROM plantilla_mensaje WHERE codigo = 'CHAT_MENSAJE_NUEVO_IN_APP'), 1, 'es-BO', 'Tenés un mensaje nuevo', 'Tenés un mensaje nuevo en tus conversaciones de AportaYa.', '{}'::jsonb, '[{"tipo": "APP", "texto": "Ver mensajes", "ruta": "/conversaciones"}]'::jsonb, NULL, '2026-12-05T00:00:00-04:00', NULL)
ON CONFLICT (plantilla_id, idioma, version) DO NOTHING;
