-- Índices y restricciones de unicidad del módulo 04 — Entregas de Fondo
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE INDEX IF NOT EXISTS ix_entrega_fondo_grupo_id
  ON entregas.entrega_fondo (grupo_id);

CREATE INDEX IF NOT EXISTS ix_entrega_fondo_beneficiario_participante_id
  ON entregas.entrega_fondo (beneficiario_participante_id);

CREATE INDEX IF NOT EXISTS ix_entrega_fondo_estado
  ON entregas.entrega_fondo (estado);

CREATE INDEX IF NOT EXISTS ix_entrega_fondo_fecha_programada
  ON entregas.entrega_fondo (fecha_programada);

CREATE INDEX IF NOT EXISTS ix_deduccion_entrega_entrega_id
  ON entregas.deduccion_entrega (entrega_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_regla_entrega_codigo
  ON entregas.regla_entrega (codigo);

CREATE INDEX IF NOT EXISTS ix_validacion_pre_entrega_entrega_id
  ON entregas.validacion_pre_entrega (entrega_id);

CREATE INDEX IF NOT EXISTS ix_cuenta_bancaria_beneficiario_usuario_id
  ON entregas.cuenta_bancaria_beneficiario (usuario_id);

CREATE INDEX IF NOT EXISTS ix_orden_desembolso_entrega_id
  ON entregas.orden_desembolso (entrega_id);

CREATE INDEX IF NOT EXISTS ix_orden_desembolso_estado
  ON entregas.orden_desembolso (estado);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'entregas' AND c.relname = 'uq_orden_desembolso_referencia_proveedor'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX entregas.uq_orden_desembolso_referencia_proveedor;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_orden_desembolso_referencia_proveedor
  ON entregas.orden_desembolso (referencia_proveedor);

CREATE INDEX IF NOT EXISTS ix_intento_desembolso_orden_desembolso_id
  ON entregas.intento_desembolso (orden_desembolso_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_confirmacion_recepcion_entrega_id
  ON entregas.confirmacion_recepcion (entrega_id);

CREATE INDEX IF NOT EXISTS ix_confirmacion_recepcion_estado
  ON entregas.confirmacion_recepcion (estado);

CREATE INDEX IF NOT EXISTS ix_confirmacion_recepcion_plazo_limite
  ON entregas.confirmacion_recepcion (plazo_limite);

CREATE INDEX IF NOT EXISTS ix_incidencia_entrega_entrega_id
  ON entregas.incidencia_entrega (entrega_id);

CREATE INDEX IF NOT EXISTS ix_incidencia_entrega_estado
  ON entregas.incidencia_entrega (estado);

CREATE INDEX IF NOT EXISTS ix_incidencia_entrega_fecha_limite_sla
  ON entregas.incidencia_entrega (fecha_limite_sla);

CREATE INDEX IF NOT EXISTS ix_historial_estado_entrega_entrega_id
  ON entregas.historial_estado_entrega (entrega_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_fondeo_entrega_entrega_id
  ON entregas.fondeo_entrega (entrega_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_fondeo_entrega_turno_id
  ON entregas.fondeo_entrega (turno_id);

CREATE INDEX IF NOT EXISTS ix_fondeo_entrega_estado
  ON entregas.fondeo_entrega (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_fondeo_entrega_clave_idempotencia
  ON entregas.fondeo_entrega (clave_idempotencia);

CREATE UNIQUE INDEX IF NOT EXISTS uq_evidencia_step_up_entrega_jti
  ON entregas.evidencia_step_up_entrega (jti);

CREATE INDEX IF NOT EXISTS ix_evidencia_step_up_entrega_usuario_id
  ON entregas.evidencia_step_up_entrega (usuario_id);

CREATE INDEX IF NOT EXISTS ix_evidencia_step_up_entrega_entrega_id
  ON entregas.evidencia_step_up_entrega (entrega_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_pedido_refondeo_clave_idempotencia
  ON entregas.pedido_refondeo (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_pedido_refondeo_entrega_id
  ON entregas.pedido_refondeo (entrega_id);

CREATE INDEX IF NOT EXISTS ix_turno_del_grupo_grupo_id
  ON entregas.turno_del_grupo (grupo_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_turno_del_grupo_periodo_id
  ON entregas.turno_del_grupo (periodo_id);

CREATE INDEX IF NOT EXISTS ix_oferta_turno_grupo_id
  ON entregas.oferta_turno (grupo_id);

CREATE INDEX IF NOT EXISTS ix_oferta_turno_turno_id
  ON entregas.oferta_turno (turno_id);

CREATE INDEX IF NOT EXISTS ix_oferta_turno_vendedor_usuario_id
  ON entregas.oferta_turno (vendedor_usuario_id);

CREATE INDEX IF NOT EXISTS ix_oferta_turno_estado
  ON entregas.oferta_turno (estado);

CREATE INDEX IF NOT EXISTS ix_oferta_turno_vigente_hasta
  ON entregas.oferta_turno (vigente_hasta);

CREATE UNIQUE INDEX IF NOT EXISTS uq_oferta_turno_clave_idempotencia
  ON entregas.oferta_turno (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_cesion_derecho_oferta_turno_id
  ON entregas.cesion_derecho (oferta_turno_id);

CREATE INDEX IF NOT EXISTS ix_cesion_derecho_turno_id
  ON entregas.cesion_derecho (turno_id);

CREATE INDEX IF NOT EXISTS ix_cesion_derecho_comprador_usuario_id
  ON entregas.cesion_derecho (comprador_usuario_id);

CREATE INDEX IF NOT EXISTS ix_cesion_derecho_estado
  ON entregas.cesion_derecho (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cesion_derecho_clave_idempotencia
  ON entregas.cesion_derecho (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_subasta_cupo_grupo_id
  ON entregas.subasta_cupo (grupo_id);

CREATE INDEX IF NOT EXISTS ix_subasta_cupo_cupo_id
  ON entregas.subasta_cupo (cupo_id);

CREATE INDEX IF NOT EXISTS ix_subasta_cupo_vendedor_usuario_id
  ON entregas.subasta_cupo (vendedor_usuario_id);

CREATE INDEX IF NOT EXISTS ix_subasta_cupo_estado
  ON entregas.subasta_cupo (estado);

CREATE INDEX IF NOT EXISTS ix_subasta_cupo_cierra_en
  ON entregas.subasta_cupo (cierra_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_subasta_cupo_clave_idempotencia
  ON entregas.subasta_cupo (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_puja_subasta_subasta_cupo_id
  ON entregas.puja_subasta (subasta_cupo_id);

CREATE INDEX IF NOT EXISTS ix_puja_subasta_postor_usuario_id
  ON entregas.puja_subasta (postor_usuario_id);

CREATE INDEX IF NOT EXISTS ix_puja_subasta_estado
  ON entregas.puja_subasta (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_puja_subasta_clave_idempotencia
  ON entregas.puja_subasta (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_verificacion_cuenta_destino_cuenta_destino_id
  ON entregas.verificacion_cuenta_destino (cuenta_destino_id);

CREATE INDEX IF NOT EXISTS ix_verificacion_cuenta_destino_verificada_por
  ON entregas.verificacion_cuenta_destino (verificada_por);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'entregas' AND c.relname = 'uq_verificacion_cuenta_destino_revisa_a_id'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX entregas.uq_verificacion_cuenta_destino_revisa_a_id;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_verificacion_cuenta_destino_revisa_a_id
  ON entregas.verificacion_cuenta_destino (revisa_a_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_verificacion_cuenta_destino_jti
  ON entregas.verificacion_cuenta_destino (jti);

CREATE UNIQUE INDEX IF NOT EXISTS uq_verificacion_cuenta_destino_clave_idempotencia
  ON entregas.verificacion_cuenta_destino (clave_idempotencia);
