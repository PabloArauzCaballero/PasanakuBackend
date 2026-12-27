-- Claves foráneas del módulo 17 — Conversaciones del marketplace
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Se aplican después de crear todas las tablas: el modelo tiene
-- referencias circulares entre módulos.
--
-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene
-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también
-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de
-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el
-- modelo quede corregido al reaplicar.

ALTER TABLE conversaciones.adjunto_chat DROP CONSTRAINT IF EXISTS fk_adjunto_chat_conversacion_id;
ALTER TABLE conversaciones.adjunto_chat
  ADD CONSTRAINT fk_adjunto_chat_conversacion_id
  FOREIGN KEY (conversacion_id) REFERENCES conversaciones.conversacion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.adjunto_chat DROP CONSTRAINT IF EXISTS fk_adjunto_chat_mensaje_chat_id;
ALTER TABLE conversaciones.adjunto_chat
  ADD CONSTRAINT fk_adjunto_chat_mensaje_chat_id
  FOREIGN KEY (mensaje_chat_id) REFERENCES conversaciones.mensaje_chat (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.adjunto_chat DROP CONSTRAINT IF EXISTS fk_adjunto_chat_subido_por;
ALTER TABLE conversaciones.adjunto_chat
  ADD CONSTRAINT fk_adjunto_chat_subido_por
  FOREIGN KEY (subido_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.adjunto_ticket DROP CONSTRAINT IF EXISTS fk_adjunto_ticket_mensaje_ticket_id;
ALTER TABLE conversaciones.adjunto_ticket
  ADD CONSTRAINT fk_adjunto_ticket_mensaje_ticket_id
  FOREIGN KEY (mensaje_ticket_id) REFERENCES conversaciones.mensaje_ticket (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.adjunto_ticket DROP CONSTRAINT IF EXISTS fk_adjunto_ticket_subido_por;
ALTER TABLE conversaciones.adjunto_ticket
  ADD CONSTRAINT fk_adjunto_ticket_subido_por
  FOREIGN KEY (subido_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.adjunto_ticket DROP CONSTRAINT IF EXISTS fk_adjunto_ticket_ticket_atencion_id;
ALTER TABLE conversaciones.adjunto_ticket
  ADD CONSTRAINT fk_adjunto_ticket_ticket_atencion_id
  FOREIGN KEY (ticket_atencion_id) REFERENCES conversaciones.ticket_atencion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.boleto_tiempo_real DROP CONSTRAINT IF EXISTS fk_boleto_tiempo_real_usuario_id;
ALTER TABLE conversaciones.boleto_tiempo_real
  ADD CONSTRAINT fk_boleto_tiempo_real_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.carpeta_chat DROP CONSTRAINT IF EXISTS fk_carpeta_chat_creada_por;
ALTER TABLE conversaciones.carpeta_chat
  ADD CONSTRAINT fk_carpeta_chat_creada_por
  FOREIGN KEY (creada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.conversacion DROP CONSTRAINT IF EXISTS fk_conversacion_carpeta_chat_id;
ALTER TABLE conversaciones.conversacion
  ADD CONSTRAINT fk_conversacion_carpeta_chat_id
  FOREIGN KEY (carpeta_chat_id) REFERENCES conversaciones.carpeta_chat (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.conversacion DROP CONSTRAINT IF EXISTS fk_conversacion_cliente_id;
ALTER TABLE conversaciones.conversacion
  ADD CONSTRAINT fk_conversacion_cliente_id
  FOREIGN KEY (cliente_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.denuncia_mensaje DROP CONSTRAINT IF EXISTS fk_denuncia_mensaje_denunciada_por;
ALTER TABLE conversaciones.denuncia_mensaje
  ADD CONSTRAINT fk_denuncia_mensaje_denunciada_por
  FOREIGN KEY (denunciada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.denuncia_mensaje DROP CONSTRAINT IF EXISTS fk_denuncia_mensaje_mensaje_chat_id;
ALTER TABLE conversaciones.denuncia_mensaje
  ADD CONSTRAINT fk_denuncia_mensaje_mensaje_chat_id
  FOREIGN KEY (mensaje_chat_id) REFERENCES conversaciones.mensaje_chat (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.denuncia_mensaje DROP CONSTRAINT IF EXISTS fk_denuncia_mensaje_resuelta_por;
ALTER TABLE conversaciones.denuncia_mensaje
  ADD CONSTRAINT fk_denuncia_mensaje_resuelta_por
  FOREIGN KEY (resuelta_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.encuesta_ticket DROP CONSTRAINT IF EXISTS fk_encuesta_ticket_ticket_atencion_id;
ALTER TABLE conversaciones.encuesta_ticket
  ADD CONSTRAINT fk_encuesta_ticket_ticket_atencion_id
  FOREIGN KEY (ticket_atencion_id) REFERENCES conversaciones.ticket_atencion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.evento_conversacion DROP CONSTRAINT IF EXISTS fk_evento_conversacion_conversacion_id;
ALTER TABLE conversaciones.evento_conversacion
  ADD CONSTRAINT fk_evento_conversacion_conversacion_id
  FOREIGN KEY (conversacion_id) REFERENCES conversaciones.conversacion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.evento_conversacion DROP CONSTRAINT IF EXISTS fk_evento_conversacion_mensaje_chat_id;
ALTER TABLE conversaciones.evento_conversacion
  ADD CONSTRAINT fk_evento_conversacion_mensaje_chat_id
  FOREIGN KEY (mensaje_chat_id) REFERENCES conversaciones.mensaje_chat (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.evento_ticket DROP CONSTRAINT IF EXISTS fk_evento_ticket_actor_id;
ALTER TABLE conversaciones.evento_ticket
  ADD CONSTRAINT fk_evento_ticket_actor_id
  FOREIGN KEY (actor_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.evento_ticket DROP CONSTRAINT IF EXISTS fk_evento_ticket_ticket_atencion_id;
ALTER TABLE conversaciones.evento_ticket
  ADD CONSTRAINT fk_evento_ticket_ticket_atencion_id
  FOREIGN KEY (ticket_atencion_id) REFERENCES conversaciones.ticket_atencion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.mensaje_chat DROP CONSTRAINT IF EXISTS fk_mensaje_chat_autor_id;
ALTER TABLE conversaciones.mensaje_chat
  ADD CONSTRAINT fk_mensaje_chat_autor_id
  FOREIGN KEY (autor_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.mensaje_chat DROP CONSTRAINT IF EXISTS fk_mensaje_chat_conversacion_id;
ALTER TABLE conversaciones.mensaje_chat
  ADD CONSTRAINT fk_mensaje_chat_conversacion_id
  FOREIGN KEY (conversacion_id) REFERENCES conversaciones.conversacion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.mensaje_oculto DROP CONSTRAINT IF EXISTS fk_mensaje_oculto_mensaje_chat_id;
ALTER TABLE conversaciones.mensaje_oculto
  ADD CONSTRAINT fk_mensaje_oculto_mensaje_chat_id
  FOREIGN KEY (mensaje_chat_id) REFERENCES conversaciones.mensaje_chat (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.mensaje_oculto DROP CONSTRAINT IF EXISTS fk_mensaje_oculto_usuario_id;
ALTER TABLE conversaciones.mensaje_oculto
  ADD CONSTRAINT fk_mensaje_oculto_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.mensaje_ticket DROP CONSTRAINT IF EXISTS fk_mensaje_ticket_autor_id;
ALTER TABLE conversaciones.mensaje_ticket
  ADD CONSTRAINT fk_mensaje_ticket_autor_id
  FOREIGN KEY (autor_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.mensaje_ticket DROP CONSTRAINT IF EXISTS fk_mensaje_ticket_ticket_atencion_id;
ALTER TABLE conversaciones.mensaje_ticket
  ADD CONSTRAINT fk_mensaje_ticket_ticket_atencion_id
  FOREIGN KEY (ticket_atencion_id) REFERENCES conversaciones.ticket_atencion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.miembro_socio_chat DROP CONSTRAINT IF EXISTS fk_miembro_socio_chat_usuario_id;
ALTER TABLE conversaciones.miembro_socio_chat
  ADD CONSTRAINT fk_miembro_socio_chat_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.nota_ticket DROP CONSTRAINT IF EXISTS fk_nota_ticket_autor_id;
ALTER TABLE conversaciones.nota_ticket
  ADD CONSTRAINT fk_nota_ticket_autor_id
  FOREIGN KEY (autor_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.nota_ticket DROP CONSTRAINT IF EXISTS fk_nota_ticket_ticket_atencion_id;
ALTER TABLE conversaciones.nota_ticket
  ADD CONSTRAINT fk_nota_ticket_ticket_atencion_id
  FOREIGN KEY (ticket_atencion_id) REFERENCES conversaciones.ticket_atencion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.operador_soporte DROP CONSTRAINT IF EXISTS fk_operador_soporte_operador_id;
ALTER TABLE conversaciones.operador_soporte
  ADD CONSTRAINT fk_operador_soporte_operador_id
  FOREIGN KEY (operador_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.participante_conversacion DROP CONSTRAINT IF EXISTS fk_participante_conversacion_conversacion_id;
ALTER TABLE conversaciones.participante_conversacion
  ADD CONSTRAINT fk_participante_conversacion_conversacion_id
  FOREIGN KEY (conversacion_id) REFERENCES conversaciones.conversacion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.participante_conversacion DROP CONSTRAINT IF EXISTS fk_participante_conversacion_usuario_id;
ALTER TABLE conversaciones.participante_conversacion
  ADD CONSTRAINT fk_participante_conversacion_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.preferencia_chat DROP CONSTRAINT IF EXISTS fk_preferencia_chat_usuario_id;
ALTER TABLE conversaciones.preferencia_chat
  ADD CONSTRAINT fk_preferencia_chat_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.reaccion_chat DROP CONSTRAINT IF EXISTS fk_reaccion_chat_mensaje_chat_id;
ALTER TABLE conversaciones.reaccion_chat
  ADD CONSTRAINT fk_reaccion_chat_mensaje_chat_id
  FOREIGN KEY (mensaje_chat_id) REFERENCES conversaciones.mensaje_chat (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.reaccion_chat DROP CONSTRAINT IF EXISTS fk_reaccion_chat_usuario_id;
ALTER TABLE conversaciones.reaccion_chat
  ADD CONSTRAINT fk_reaccion_chat_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.reclamo_entrega DROP CONSTRAINT IF EXISTS fk_reclamo_entrega_abierto_por;
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT fk_reclamo_entrega_abierto_por
  FOREIGN KEY (abierto_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.reclamo_entrega DROP CONSTRAINT IF EXISTS fk_reclamo_entrega_cliente_id;
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT fk_reclamo_entrega_cliente_id
  FOREIGN KEY (cliente_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.reclamo_entrega DROP CONSTRAINT IF EXISTS fk_reclamo_entrega_propuesta_por;
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT fk_reclamo_entrega_propuesta_por
  FOREIGN KEY (propuesta_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.reclamo_entrega DROP CONSTRAINT IF EXISTS fk_reclamo_entrega_resuelto_por;
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT fk_reclamo_entrega_resuelto_por
  FOREIGN KEY (resuelto_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.reclamo_entrega DROP CONSTRAINT IF EXISTS fk_reclamo_entrega_ticket_atencion_id;
ALTER TABLE conversaciones.reclamo_entrega
  ADD CONSTRAINT fk_reclamo_entrega_ticket_atencion_id
  FOREIGN KEY (ticket_atencion_id) REFERENCES conversaciones.ticket_atencion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.respuesta_guardada DROP CONSTRAINT IF EXISTS fk_respuesta_guardada_actualizada_por;
ALTER TABLE conversaciones.respuesta_guardada
  ADD CONSTRAINT fk_respuesta_guardada_actualizada_por
  FOREIGN KEY (actualizada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.respuesta_guardada DROP CONSTRAINT IF EXISTS fk_respuesta_guardada_creada_por;
ALTER TABLE conversaciones.respuesta_guardada
  ADD CONSTRAINT fk_respuesta_guardada_creada_por
  FOREIGN KEY (creada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.ticket_atencion DROP CONSTRAINT IF EXISTS fk_ticket_atencion_asignado_a;
ALTER TABLE conversaciones.ticket_atencion
  ADD CONSTRAINT fk_ticket_atencion_asignado_a
  FOREIGN KEY (asignado_a) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE conversaciones.ticket_atencion DROP CONSTRAINT IF EXISTS fk_ticket_atencion_persona_id;
ALTER TABLE conversaciones.ticket_atencion
  ADD CONSTRAINT fk_ticket_atencion_persona_id
  FOREIGN KEY (persona_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.version_respuesta_guardada DROP CONSTRAINT IF EXISTS fk_version_respuesta_guardada_autor_id;
ALTER TABLE conversaciones.version_respuesta_guardada
  ADD CONSTRAINT fk_version_respuesta_guardada_autor_id
  FOREIGN KEY (autor_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE conversaciones.version_respuesta_guardada DROP CONSTRAINT IF EXISTS fk_version_respuesta_guardada_respuesta_guardada_id;
ALTER TABLE conversaciones.version_respuesta_guardada
  ADD CONSTRAINT fk_version_respuesta_guardada_respuesta_guardada_id
  FOREIGN KEY (respuesta_guardada_id) REFERENCES conversaciones.respuesta_guardada (id) ON DELETE RESTRICT ON UPDATE CASCADE;
