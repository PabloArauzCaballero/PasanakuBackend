-- Índices y restricciones de unicidad del módulo 07 — Organizador y Automatización
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE UNIQUE INDEX IF NOT EXISTS uq_organizador_usuario_id
  ON organizador.organizador (usuario_id);

CREATE INDEX IF NOT EXISTS ix_organizador_estado
  ON organizador.organizador (estado);

CREATE INDEX IF NOT EXISTS ix_solicitud_organizador_usuario_id
  ON organizador.solicitud_organizador (usuario_id);

CREATE INDEX IF NOT EXISTS ix_diligencia_reforzada_comprobada_usuario_id
  ON organizador.diligencia_reforzada_comprobada (usuario_id);

CREATE INDEX IF NOT EXISTS ix_decision_habilitacion_solicitud_id
  ON organizador.decision_habilitacion (solicitud_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_decision_habilitacion_clave_idempotencia
  ON organizador.decision_habilitacion (clave_idempotencia);

CREATE UNIQUE INDEX IF NOT EXISTS uq_decision_habilitacion_solicitud_id_revision
  ON organizador.decision_habilitacion (solicitud_id, revision);

CREATE UNIQUE INDEX IF NOT EXISTS uq_requisito_habilitacion_codigo
  ON organizador.requisito_habilitacion (codigo);

CREATE INDEX IF NOT EXISTS ix_capacitacion_organizador_organizador_id
  ON organizador.capacitacion_organizador (organizador_id);

CREATE INDEX IF NOT EXISTS ix_contrato_organizador_organizador_id
  ON organizador.contrato_organizador (organizador_id);

CREATE INDEX IF NOT EXISTS ix_evaluacion_desempeno_organizador_id
  ON organizador.evaluacion_desempeno (organizador_id);

CREATE INDEX IF NOT EXISTS ix_metrica_organizador_evaluacion_id
  ON organizador.metrica_organizador (evaluacion_id);

CREATE INDEX IF NOT EXISTS ix_sancion_organizador_organizador_id
  ON organizador.sancion_organizador (organizador_id);

CREATE INDEX IF NOT EXISTS ix_sancion_organizador_estado
  ON organizador.sancion_organizador (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_regla_automatizacion_codigo
  ON organizador.regla_automatizacion (codigo);

CREATE INDEX IF NOT EXISTS ix_tarea_automatizada_regla_id
  ON organizador.tarea_automatizada (regla_id);

CREATE INDEX IF NOT EXISTS ix_tarea_automatizada_grupo_id
  ON organizador.tarea_automatizada (grupo_id);

CREATE INDEX IF NOT EXISTS ix_tarea_automatizada_programada_para
  ON organizador.tarea_automatizada (programada_para);

CREATE INDEX IF NOT EXISTS ix_tarea_automatizada_estado
  ON organizador.tarea_automatizada (estado);

CREATE INDEX IF NOT EXISTS ix_ejecucion_tarea_tarea_id
  ON organizador.ejecucion_tarea (tarea_id);
