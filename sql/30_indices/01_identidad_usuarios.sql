-- Índices y restricciones de unicidad del módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_codigo_publico
  ON identidad.usuario (codigo_publico);

CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_telefono_e164
  ON identidad.usuario (telefono_e164);

CREATE INDEX IF NOT EXISTS ix_usuario_telefono_e164
  ON identidad.usuario (telefono_e164);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'identidad' AND c.relname = 'uq_usuario_correo'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX identidad.uq_usuario_correo;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_correo
  ON identidad.usuario (correo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_direccion_usuario_usuario_id
  ON identidad.direccion_usuario (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_perfil_financiero_usuario_id
  ON identidad.perfil_financiero (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_credencial_acceso_usuario_id
  ON identidad.credencial_acceso (usuario_id);

CREATE INDEX IF NOT EXISTS ix_historial_credencial_usuario_id
  ON identidad.historial_credencial (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_politica_token_vigente_desde_proposito
  ON identidad.politica_token (vigente_desde, proposito);

CREATE INDEX IF NOT EXISTS ix_token_verificacion_usuario_id
  ON identidad.token_verificacion (usuario_id);

CREATE INDEX IF NOT EXISTS ix_token_verificacion_proposito
  ON identidad.token_verificacion (proposito);

CREATE UNIQUE INDEX IF NOT EXISTS uq_token_verificacion_hash_token
  ON identidad.token_verificacion (hash_token);

CREATE INDEX IF NOT EXISTS ix_token_verificacion_estado
  ON identidad.token_verificacion (estado);

CREATE INDEX IF NOT EXISTS ix_token_verificacion_expira_en
  ON identidad.token_verificacion (expira_en);

CREATE INDEX IF NOT EXISTS ix_token_verificacion_correlation_id
  ON identidad.token_verificacion (correlation_id);

CREATE INDEX IF NOT EXISTS ix_intento_validacion_token_token_id
  ON identidad.intento_validacion_token (token_id);

CREATE INDEX IF NOT EXISTS ix_factor_mfa_usuario_id
  ON identidad.factor_mfa (usuario_id);

CREATE INDEX IF NOT EXISTS ix_dispositivo_usuario_id
  ON identidad.dispositivo (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_dispositivo_usuario_id_huella
  ON identidad.dispositivo (usuario_id, huella);

CREATE INDEX IF NOT EXISTS ix_sesion_usuario_id
  ON identidad.sesion (usuario_id);

CREATE INDEX IF NOT EXISTS ix_sesion_expira_en
  ON identidad.sesion (expira_en);

CREATE INDEX IF NOT EXISTS ix_sesion_revocada_en
  ON identidad.sesion (revocada_en);

CREATE INDEX IF NOT EXISTS ix_intento_autenticacion_usuario_id
  ON identidad.intento_autenticacion (usuario_id);

CREATE INDEX IF NOT EXISTS ix_intento_autenticacion_identificador_usado
  ON identidad.intento_autenticacion (identificador_usado);

CREATE INDEX IF NOT EXISTS ix_intento_autenticacion_fecha_hora
  ON identidad.intento_autenticacion (fecha_hora);

CREATE INDEX IF NOT EXISTS ix_intento_autenticacion_ip_origen
  ON identidad.intento_autenticacion (ip_origen);

CREATE INDEX IF NOT EXISTS ix_bloqueo_cuenta_usuario_id
  ON identidad.bloqueo_cuenta (usuario_id);

CREATE INDEX IF NOT EXISTS ix_restriccion_usuario_usuario_id
  ON identidad.restriccion_usuario (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_alcance_invitacion_token_id
  ON identidad.alcance_invitacion (token_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_alcance_invitacion_clave_emision
  ON identidad.alcance_invitacion (clave_emision);

CREATE INDEX IF NOT EXISTS ix_referencia_personal_usuario_id
  ON identidad.referencia_personal (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_rol_codigo
  ON identidad.rol (codigo);

CREATE INDEX IF NOT EXISTS ix_solicitud_cambio_rol_rol_id
  ON identidad.solicitud_cambio_rol (rol_id);

CREATE INDEX IF NOT EXISTS ix_solicitud_cambio_rol_propuesta_por
  ON identidad.solicitud_cambio_rol (propuesta_por);

CREATE INDEX IF NOT EXISTS ix_excepcion_segregacion_usuario_id
  ON identidad.excepcion_segregacion (usuario_id);

CREATE INDEX IF NOT EXISTS ix_excepcion_segregacion_rol_id
  ON identidad.excepcion_segregacion (rol_id);

CREATE INDEX IF NOT EXISTS ix_solicitud_de_ficha_usuario_id
  ON identidad.solicitud_de_ficha (usuario_id);

CREATE INDEX IF NOT EXISTS ix_revision_de_acceso_revisada_por
  ON identidad.revision_de_acceso (revisada_por);

CREATE INDEX IF NOT EXISTS ix_revision_de_acceso_revisada_en
  ON identidad.revision_de_acceso (revisada_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_revision_de_acceso_clave_idempotencia
  ON identidad.revision_de_acceso (clave_idempotencia);

CREATE UNIQUE INDEX IF NOT EXISTS uq_decision_de_acceso_codigo
  ON identidad.decision_de_acceso (codigo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cuenta_servicio_usuario_id
  ON identidad.cuenta_servicio (usuario_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_servicio_rol_id
  ON identidad.cuenta_servicio (rol_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_servicio_vence_en
  ON identidad.cuenta_servicio (vence_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_permiso_codigo
  ON identidad.permiso (codigo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_par_incompatible_permiso_a_id_permiso_b_id
  ON identidad.par_incompatible (permiso_a_id, permiso_b_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_interno_usuario_id
  ON identidad.usuario_interno (usuario_id);

CREATE INDEX IF NOT EXISTS ix_asignacion_rol_usuario_id
  ON identidad.asignacion_rol (usuario_id);

CREATE INDEX IF NOT EXISTS ix_consentimiento_usuario_id
  ON identidad.consentimiento (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_preferencia_notificacion_usuario_id
  ON identidad.preferencia_notificacion (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_reputacion_usuario_usuario_id
  ON identidad.reputacion_usuario (usuario_id);

CREATE INDEX IF NOT EXISTS ix_solicitud_baja_usuario_id
  ON identidad.solicitud_baja (usuario_id);

CREATE INDEX IF NOT EXISTS ix_progreso_tutorial_usuario_id
  ON identidad.progreso_tutorial (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_progreso_tutorial_usuario_id_tutorial_id
  ON identidad.progreso_tutorial (usuario_id, tutorial_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_politica_medida_cuenta_version
  ON identidad.politica_medida_cuenta (version);

CREATE INDEX IF NOT EXISTS ix_expediente_medida_cuenta_usuario_id
  ON identidad.expediente_medida_cuenta (usuario_id);

CREATE INDEX IF NOT EXISTS ix_expediente_medida_cuenta_estado
  ON identidad.expediente_medida_cuenta (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_expediente_medida_cuenta_clave_idempotencia
  ON identidad.expediente_medida_cuenta (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_evidencia_medida_cuenta_expediente_medida_cuenta_id
  ON identidad.evidencia_medida_cuenta (expediente_medida_cuenta_id);

CREATE INDEX IF NOT EXISTS ix_texto_de_medida_cuenta_expediente_medida_cuenta_id
  ON identidad.texto_de_medida_cuenta (expediente_medida_cuenta_id);

CREATE INDEX IF NOT EXISTS ix_hecho_del_aviso_de_medida_expediente_medida_cuenta_id
  ON identidad.hecho_del_aviso_de_medida (expediente_medida_cuenta_id);

CREATE INDEX IF NOT EXISTS ix_historial_estado_medida_cuenta_expediente_medida_cuenta_id
  ON identidad.historial_estado_medida_cuenta (expediente_medida_cuenta_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_apelacion_medida_cuenta_expediente_medida_cuenta_id
  ON identidad.apelacion_medida_cuenta (expediente_medida_cuenta_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_evidencia_step_up_consumida_jti
  ON identidad.evidencia_step_up_consumida (jti);

CREATE INDEX IF NOT EXISTS ix_evidencia_step_up_consumida_usuario_id
  ON identidad.evidencia_step_up_consumida (usuario_id);

CREATE INDEX IF NOT EXISTS ix_evidencia_step_up_consumida_vence_en
  ON identidad.evidencia_step_up_consumida (vence_en);

CREATE INDEX IF NOT EXISTS ix_desafio_step_up_usuario_id
  ON identidad.desafio_step_up (usuario_id);

CREATE INDEX IF NOT EXISTS ix_desafio_step_up_expira_en
  ON identidad.desafio_step_up (expira_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tope_de_consulta_operacion_ventana_desde_usuario_id
  ON identidad.tope_de_consulta (operacion, ventana_desde, usuario_id);

CREATE INDEX IF NOT EXISTS ix_envio_de_correo_usuario_id
  ON identidad.envio_de_correo (usuario_id);

CREATE INDEX IF NOT EXISTS ix_envio_de_correo_huella_de_red
  ON identidad.envio_de_correo (huella_de_red);

CREATE INDEX IF NOT EXISTS ix_envio_de_correo_negocio_id
  ON identidad.envio_de_correo (negocio_id);

CREATE INDEX IF NOT EXISTS ix_envio_de_correo_reservado_en
  ON identidad.envio_de_correo (reservado_en);

CREATE INDEX IF NOT EXISTS ix_solicitud_recuperacion_acceso_usuario_id
  ON identidad.solicitud_recuperacion_acceso (usuario_id);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'identidad' AND c.relname = 'uq_solicitud_recuperacion_acceso_token_id'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX identidad.uq_solicitud_recuperacion_acceso_token_id;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitud_recuperacion_acceso_token_id
  ON identidad.solicitud_recuperacion_acceso (token_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitud_recuperacion_acceso_clave_idempotencia
  ON identidad.solicitud_recuperacion_acceso (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_recuperacion_asistida_usuario_id
  ON identidad.recuperacion_asistida (usuario_id);

CREATE INDEX IF NOT EXISTS ix_recuperacion_asistida_correo_nuevo
  ON identidad.recuperacion_asistida (correo_nuevo);

CREATE INDEX IF NOT EXISTS ix_recuperacion_asistida_huella_identificador
  ON identidad.recuperacion_asistida (huella_identificador);

CREATE INDEX IF NOT EXISTS ix_recuperacion_asistida_huella_dispositivo
  ON identidad.recuperacion_asistida (huella_dispositivo);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'identidad' AND c.relname = 'uq_recuperacion_asistida_hash_credencial'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX identidad.uq_recuperacion_asistida_hash_credencial;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_recuperacion_asistida_hash_credencial
  ON identidad.recuperacion_asistida (hash_credencial);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'identidad' AND c.relname = 'uq_recuperacion_asistida_token_id'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX identidad.uq_recuperacion_asistida_token_id;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_recuperacion_asistida_token_id
  ON identidad.recuperacion_asistida (token_id);

CREATE INDEX IF NOT EXISTS ix_recuperacion_asistida_ip_origen
  ON identidad.recuperacion_asistida (ip_origen);
