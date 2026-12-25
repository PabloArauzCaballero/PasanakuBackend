-- Índices y restricciones de unicidad del módulo 17 — Conversaciones del marketplace
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE INDEX IF NOT EXISTS ix_conversacion_cliente_id
  ON conversaciones.conversacion (cliente_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_conversacion_cliente_id_socio_comercial_id
  ON conversaciones.conversacion (cliente_id, socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_conversacion_socio_comercial_id
  ON conversaciones.conversacion (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_conversacion_estado
  ON conversaciones.conversacion (estado);

CREATE INDEX IF NOT EXISTS ix_conversacion_carpeta_chat_id
  ON conversaciones.conversacion (carpeta_chat_id);

CREATE INDEX IF NOT EXISTS ix_conversacion_ultimo_mensaje_en
  ON conversaciones.conversacion (ultimo_mensaje_en);

CREATE INDEX IF NOT EXISTS ix_participante_conversacion_conversacion_id
  ON conversaciones.participante_conversacion (conversacion_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_participante_conversacion_conversacion_id_usuario_id
  ON conversaciones.participante_conversacion (conversacion_id, usuario_id);

CREATE INDEX IF NOT EXISTS ix_participante_conversacion_usuario_id
  ON conversaciones.participante_conversacion (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_preferencia_chat_usuario_id
  ON conversaciones.preferencia_chat (usuario_id);

CREATE INDEX IF NOT EXISTS ix_miembro_socio_chat_socio_comercial_id
  ON conversaciones.miembro_socio_chat (socio_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_miembro_socio_chat_socio_comercial_id_usuario_id
  ON conversaciones.miembro_socio_chat (socio_comercial_id, usuario_id);

CREATE INDEX IF NOT EXISTS ix_miembro_socio_chat_usuario_id
  ON conversaciones.miembro_socio_chat (usuario_id);

CREATE INDEX IF NOT EXISTS ix_carpeta_chat_socio_comercial_id
  ON conversaciones.carpeta_chat (socio_comercial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_carpeta_chat_socio_comercial_id_nombre
  ON conversaciones.carpeta_chat (socio_comercial_id, nombre);

CREATE INDEX IF NOT EXISTS ix_mensaje_chat_conversacion_id
  ON conversaciones.mensaje_chat (conversacion_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_mensaje_chat_conversacion_id_secuencia
  ON conversaciones.mensaje_chat (conversacion_id, secuencia);

CREATE INDEX IF NOT EXISTS ix_mensaje_chat_autor_id
  ON conversaciones.mensaje_chat (autor_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_mensaje_chat_autor_id_id_cliente
  ON conversaciones.mensaje_chat (autor_id, id_cliente);

CREATE INDEX IF NOT EXISTS ix_mensaje_chat_estado_moderacion
  ON conversaciones.mensaje_chat (estado_moderacion);

CREATE INDEX IF NOT EXISTS ix_mensaje_chat_retener_hasta
  ON conversaciones.mensaje_chat (retener_hasta);

CREATE INDEX IF NOT EXISTS ix_adjunto_chat_conversacion_id
  ON conversaciones.adjunto_chat (conversacion_id);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'conversaciones' AND c.relname = 'uq_adjunto_chat_mensaje_chat_id'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX conversaciones.uq_adjunto_chat_mensaje_chat_id;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_adjunto_chat_mensaje_chat_id
  ON conversaciones.adjunto_chat (mensaje_chat_id);

CREATE INDEX IF NOT EXISTS ix_adjunto_chat_subido_por
  ON conversaciones.adjunto_chat (subido_por);

CREATE INDEX IF NOT EXISTS ix_adjunto_chat_estado
  ON conversaciones.adjunto_chat (estado);

CREATE INDEX IF NOT EXISTS ix_reaccion_chat_mensaje_chat_id
  ON conversaciones.reaccion_chat (mensaje_chat_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_reaccion_chat_mensaje_chat_id_usuario_id
  ON conversaciones.reaccion_chat (mensaje_chat_id, usuario_id);

CREATE INDEX IF NOT EXISTS ix_mensaje_oculto_mensaje_chat_id
  ON conversaciones.mensaje_oculto (mensaje_chat_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_mensaje_oculto_mensaje_chat_id_usuario_id
  ON conversaciones.mensaje_oculto (mensaje_chat_id, usuario_id);

CREATE INDEX IF NOT EXISTS ix_mensaje_oculto_usuario_id
  ON conversaciones.mensaje_oculto (usuario_id);

CREATE INDEX IF NOT EXISTS ix_denuncia_mensaje_mensaje_chat_id
  ON conversaciones.denuncia_mensaje (mensaje_chat_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_denuncia_mensaje_mensaje_chat_id_denunciada_por
  ON conversaciones.denuncia_mensaje (mensaje_chat_id, denunciada_por);

CREATE INDEX IF NOT EXISTS ix_denuncia_mensaje_estado
  ON conversaciones.denuncia_mensaje (estado);

CREATE INDEX IF NOT EXISTS ix_evento_conversacion_conversacion_id
  ON conversaciones.evento_conversacion (conversacion_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_evento_conversacion_conversacion_id_version
  ON conversaciones.evento_conversacion (conversacion_id, version);

CREATE INDEX IF NOT EXISTS ix_evento_conversacion_ocurrido_en
  ON conversaciones.evento_conversacion (ocurrido_en);

CREATE INDEX IF NOT EXISTS ix_boleto_tiempo_real_usuario_id
  ON conversaciones.boleto_tiempo_real (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_boleto_tiempo_real_hash_boleto
  ON conversaciones.boleto_tiempo_real (hash_boleto);

CREATE INDEX IF NOT EXISTS ix_boleto_tiempo_real_vence_en
  ON conversaciones.boleto_tiempo_real (vence_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ticket_atencion_codigo
  ON conversaciones.ticket_atencion (codigo);

CREATE INDEX IF NOT EXISTS ix_ticket_atencion_persona_id
  ON conversaciones.ticket_atencion (persona_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ticket_atencion_persona_id_id_cliente
  ON conversaciones.ticket_atencion (persona_id, id_cliente);

CREATE INDEX IF NOT EXISTS ix_ticket_atencion_estado
  ON conversaciones.ticket_atencion (estado);

CREATE INDEX IF NOT EXISTS ix_ticket_atencion_asignado_a
  ON conversaciones.ticket_atencion (asignado_a);

CREATE INDEX IF NOT EXISTS ix_ticket_atencion_ultimo_movimiento_en
  ON conversaciones.ticket_atencion (ultimo_movimiento_en);

CREATE INDEX IF NOT EXISTS ix_ticket_atencion_proximo_vencimiento_en
  ON conversaciones.ticket_atencion (proximo_vencimiento_en);

CREATE INDEX IF NOT EXISTS ix_ticket_atencion_resuelto_en
  ON conversaciones.ticket_atencion (resuelto_en);

CREATE INDEX IF NOT EXISTS ix_mensaje_ticket_ticket_atencion_id
  ON conversaciones.mensaje_ticket (ticket_atencion_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_mensaje_ticket_ticket_atencion_id_secuencia
  ON conversaciones.mensaje_ticket (ticket_atencion_id, secuencia);

CREATE INDEX IF NOT EXISTS ix_mensaje_ticket_autor_id
  ON conversaciones.mensaje_ticket (autor_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_mensaje_ticket_autor_id_id_cliente
  ON conversaciones.mensaje_ticket (autor_id, id_cliente);

CREATE INDEX IF NOT EXISTS ix_nota_ticket_ticket_atencion_id
  ON conversaciones.nota_ticket (ticket_atencion_id);

CREATE INDEX IF NOT EXISTS ix_nota_ticket_autor_id
  ON conversaciones.nota_ticket (autor_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_nota_ticket_autor_id_id_cliente
  ON conversaciones.nota_ticket (autor_id, id_cliente);

CREATE INDEX IF NOT EXISTS ix_evento_ticket_ticket_atencion_id
  ON conversaciones.evento_ticket (ticket_atencion_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_evento_ticket_ticket_atencion_id_version
  ON conversaciones.evento_ticket (ticket_atencion_id, version);

CREATE INDEX IF NOT EXISTS ix_adjunto_ticket_ticket_atencion_id
  ON conversaciones.adjunto_ticket (ticket_atencion_id);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'conversaciones' AND c.relname = 'uq_adjunto_ticket_mensaje_ticket_id'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX conversaciones.uq_adjunto_ticket_mensaje_ticket_id;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_adjunto_ticket_mensaje_ticket_id
  ON conversaciones.adjunto_ticket (mensaje_ticket_id);

CREATE INDEX IF NOT EXISTS ix_adjunto_ticket_subido_por
  ON conversaciones.adjunto_ticket (subido_por);

CREATE INDEX IF NOT EXISTS ix_adjunto_ticket_estado
  ON conversaciones.adjunto_ticket (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_encuesta_ticket_ticket_atencion_id
  ON conversaciones.encuesta_ticket (ticket_atencion_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_version_respuesta_guardada_version_respuesta_guardada_id
  ON conversaciones.version_respuesta_guardada (version, respuesta_guardada_id);

CREATE INDEX IF NOT EXISTS ix_version_respuesta_guardada_autor_id
  ON conversaciones.version_respuesta_guardada (autor_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_reclamo_entrega_ticket_atencion_id
  ON conversaciones.reclamo_entrega (ticket_atencion_id);

CREATE INDEX IF NOT EXISTS ix_reclamo_entrega_compra_id
  ON conversaciones.reclamo_entrega (compra_id);

CREATE INDEX IF NOT EXISTS ix_reclamo_entrega_socio_comercial_id
  ON conversaciones.reclamo_entrega (socio_comercial_id);

CREATE INDEX IF NOT EXISTS ix_reclamo_entrega_cliente_id
  ON conversaciones.reclamo_entrega (cliente_id);

CREATE INDEX IF NOT EXISTS ix_reclamo_entrega_estado
  ON conversaciones.reclamo_entrega (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_operador_soporte_operador_id
  ON conversaciones.operador_soporte (operador_id);
