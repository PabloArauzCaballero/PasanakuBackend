-- Claves foráneas del módulo 04 — Entregas de Fondo
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Se aplican después de crear todas las tablas: el modelo tiene
-- referencias circulares entre módulos.
--
-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene
-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también
-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de
-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el
-- modelo quede corregido al reaplicar.

ALTER TABLE entregas.cesion_derecho DROP CONSTRAINT IF EXISTS fk_cesion_derecho_oferta_turno_id;
ALTER TABLE entregas.cesion_derecho
  ADD CONSTRAINT fk_cesion_derecho_oferta_turno_id
  FOREIGN KEY (oferta_turno_id) REFERENCES entregas.oferta_turno (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.cesion_derecho DROP CONSTRAINT IF EXISTS fk_cesion_derecho_participante_destino_id;
ALTER TABLE entregas.cesion_derecho
  ADD CONSTRAINT fk_cesion_derecho_participante_destino_id
  FOREIGN KEY (participante_destino_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.cesion_derecho DROP CONSTRAINT IF EXISTS fk_cesion_derecho_participante_origen_id;
ALTER TABLE entregas.cesion_derecho
  ADD CONSTRAINT fk_cesion_derecho_participante_origen_id
  FOREIGN KEY (participante_origen_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.cesion_derecho DROP CONSTRAINT IF EXISTS fk_cesion_derecho_turno_id;
ALTER TABLE entregas.cesion_derecho
  ADD CONSTRAINT fk_cesion_derecho_turno_id
  FOREIGN KEY (turno_id) REFERENCES grupos.turno (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.confirmacion_recepcion DROP CONSTRAINT IF EXISTS fk_confirmacion_recepcion_entrega_id;
ALTER TABLE entregas.confirmacion_recepcion
  ADD CONSTRAINT fk_confirmacion_recepcion_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.confirmacion_recepcion DROP CONSTRAINT IF EXISTS fk_confirmacion_recepcion_token_confirmacion_id;
ALTER TABLE entregas.confirmacion_recepcion
  ADD CONSTRAINT fk_confirmacion_recepcion_token_confirmacion_id
  FOREIGN KEY (token_confirmacion_id) REFERENCES identidad.token_verificacion (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.cuenta_bancaria_beneficiario DROP CONSTRAINT IF EXISTS fk_cuenta_bancaria_beneficiario_usuario_id;
ALTER TABLE entregas.cuenta_bancaria_beneficiario
  ADD CONSTRAINT fk_cuenta_bancaria_beneficiario_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.deduccion_entrega DROP CONSTRAINT IF EXISTS fk_deduccion_entrega_entrega_id;
ALTER TABLE entregas.deduccion_entrega
  ADD CONSTRAINT fk_deduccion_entrega_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_autorizada_por;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_autorizada_por
  FOREIGN KEY (autorizada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_beneficiario_participante_id;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_beneficiario_participante_id
  FOREIGN KEY (beneficiario_participante_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_cuenta_destino_id;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_cuenta_destino_id
  FOREIGN KEY (cuenta_destino_id) REFERENCES entregas.cuenta_bancaria_beneficiario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_cupo_id;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_cupo_id
  FOREIGN KEY (cupo_id) REFERENCES grupos.cupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_ejecutada_por;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_ejecutada_por
  FOREIGN KEY (ejecutada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_grupo_id;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_periodo_id;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_periodo_id
  FOREIGN KEY (periodo_id) REFERENCES grupos.periodo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.entrega_fondo DROP CONSTRAINT IF EXISTS fk_entrega_fondo_turno_id;
ALTER TABLE entregas.entrega_fondo
  ADD CONSTRAINT fk_entrega_fondo_turno_id
  FOREIGN KEY (turno_id) REFERENCES grupos.turno (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.evidencia_step_up_entrega DROP CONSTRAINT IF EXISTS fk_evidencia_step_up_entrega_entrega_id;
ALTER TABLE entregas.evidencia_step_up_entrega
  ADD CONSTRAINT fk_evidencia_step_up_entrega_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.evidencia_step_up_entrega DROP CONSTRAINT IF EXISTS fk_evidencia_step_up_entrega_usuario_id;
ALTER TABLE entregas.evidencia_step_up_entrega
  ADD CONSTRAINT fk_evidencia_step_up_entrega_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.fondeo_entrega DROP CONSTRAINT IF EXISTS fk_fondeo_entrega_entrega_id;
ALTER TABLE entregas.fondeo_entrega
  ADD CONSTRAINT fk_fondeo_entrega_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.fondeo_entrega DROP CONSTRAINT IF EXISTS fk_fondeo_entrega_fondeada_por;
ALTER TABLE entregas.fondeo_entrega
  ADD CONSTRAINT fk_fondeo_entrega_fondeada_por
  FOREIGN KEY (fondeada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.fondeo_entrega DROP CONSTRAINT IF EXISTS fk_fondeo_entrega_turno_id;
ALTER TABLE entregas.fondeo_entrega
  ADD CONSTRAINT fk_fondeo_entrega_turno_id
  FOREIGN KEY (turno_id) REFERENCES grupos.turno (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.historial_estado_entrega DROP CONSTRAINT IF EXISTS fk_historial_estado_entrega_ejecutado_por;
ALTER TABLE entregas.historial_estado_entrega
  ADD CONSTRAINT fk_historial_estado_entrega_ejecutado_por
  FOREIGN KEY (ejecutado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.historial_estado_entrega DROP CONSTRAINT IF EXISTS fk_historial_estado_entrega_entrega_id;
ALTER TABLE entregas.historial_estado_entrega
  ADD CONSTRAINT fk_historial_estado_entrega_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.incidencia_entrega DROP CONSTRAINT IF EXISTS fk_incidencia_entrega_asignada_a;
ALTER TABLE entregas.incidencia_entrega
  ADD CONSTRAINT fk_incidencia_entrega_asignada_a
  FOREIGN KEY (asignada_a) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.incidencia_entrega DROP CONSTRAINT IF EXISTS fk_incidencia_entrega_entrega_id;
ALTER TABLE entregas.incidencia_entrega
  ADD CONSTRAINT fk_incidencia_entrega_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.incidencia_entrega DROP CONSTRAINT IF EXISTS fk_incidencia_entrega_reportada_por;
ALTER TABLE entregas.incidencia_entrega
  ADD CONSTRAINT fk_incidencia_entrega_reportada_por
  FOREIGN KEY (reportada_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.intento_desembolso DROP CONSTRAINT IF EXISTS fk_intento_desembolso_orden_desembolso_id;
ALTER TABLE entregas.intento_desembolso
  ADD CONSTRAINT fk_intento_desembolso_orden_desembolso_id
  FOREIGN KEY (orden_desembolso_id) REFERENCES entregas.orden_desembolso (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.oferta_turno DROP CONSTRAINT IF EXISTS fk_oferta_turno_cupo_id;
ALTER TABLE entregas.oferta_turno
  ADD CONSTRAINT fk_oferta_turno_cupo_id
  FOREIGN KEY (cupo_id) REFERENCES grupos.cupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.oferta_turno DROP CONSTRAINT IF EXISTS fk_oferta_turno_grupo_id;
ALTER TABLE entregas.oferta_turno
  ADD CONSTRAINT fk_oferta_turno_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.oferta_turno DROP CONSTRAINT IF EXISTS fk_oferta_turno_participante_origen_id;
ALTER TABLE entregas.oferta_turno
  ADD CONSTRAINT fk_oferta_turno_participante_origen_id
  FOREIGN KEY (participante_origen_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.oferta_turno DROP CONSTRAINT IF EXISTS fk_oferta_turno_turno_id;
ALTER TABLE entregas.oferta_turno
  ADD CONSTRAINT fk_oferta_turno_turno_id
  FOREIGN KEY (turno_id) REFERENCES grupos.turno (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.orden_desembolso DROP CONSTRAINT IF EXISTS fk_orden_desembolso_cuenta_destino_id;
ALTER TABLE entregas.orden_desembolso
  ADD CONSTRAINT fk_orden_desembolso_cuenta_destino_id
  FOREIGN KEY (cuenta_destino_id) REFERENCES entregas.cuenta_bancaria_beneficiario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.orden_desembolso DROP CONSTRAINT IF EXISTS fk_orden_desembolso_entrega_id;
ALTER TABLE entregas.orden_desembolso
  ADD CONSTRAINT fk_orden_desembolso_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.orden_desembolso DROP CONSTRAINT IF EXISTS fk_orden_desembolso_proveedor_id;
ALTER TABLE entregas.orden_desembolso
  ADD CONSTRAINT fk_orden_desembolso_proveedor_id
  FOREIGN KEY (proveedor_id) REFERENCES aportes.proveedor_pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.pedido_refondeo DROP CONSTRAINT IF EXISTS fk_pedido_refondeo_entrega_id;
ALTER TABLE entregas.pedido_refondeo
  ADD CONSTRAINT fk_pedido_refondeo_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.pedido_refondeo DROP CONSTRAINT IF EXISTS fk_pedido_refondeo_pedido_por;
ALTER TABLE entregas.pedido_refondeo
  ADD CONSTRAINT fk_pedido_refondeo_pedido_por
  FOREIGN KEY (pedido_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.puja_subasta DROP CONSTRAINT IF EXISTS fk_puja_subasta_subasta_cupo_id;
ALTER TABLE entregas.puja_subasta
  ADD CONSTRAINT fk_puja_subasta_subasta_cupo_id
  FOREIGN KEY (subasta_cupo_id) REFERENCES entregas.subasta_cupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.subasta_cupo DROP CONSTRAINT IF EXISTS fk_subasta_cupo_cupo_id;
ALTER TABLE entregas.subasta_cupo
  ADD CONSTRAINT fk_subasta_cupo_cupo_id
  FOREIGN KEY (cupo_id) REFERENCES grupos.cupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.subasta_cupo DROP CONSTRAINT IF EXISTS fk_subasta_cupo_grupo_id;
ALTER TABLE entregas.subasta_cupo
  ADD CONSTRAINT fk_subasta_cupo_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.subasta_cupo DROP CONSTRAINT IF EXISTS fk_subasta_cupo_participante_origen_id;
ALTER TABLE entregas.subasta_cupo
  ADD CONSTRAINT fk_subasta_cupo_participante_origen_id
  FOREIGN KEY (participante_origen_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.validacion_pre_entrega DROP CONSTRAINT IF EXISTS fk_validacion_pre_entrega_entrega_id;
ALTER TABLE entregas.validacion_pre_entrega
  ADD CONSTRAINT fk_validacion_pre_entrega_entrega_id
  FOREIGN KEY (entrega_id) REFERENCES entregas.entrega_fondo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.validacion_pre_entrega DROP CONSTRAINT IF EXISTS fk_validacion_pre_entrega_omitida_por;
ALTER TABLE entregas.validacion_pre_entrega
  ADD CONSTRAINT fk_validacion_pre_entrega_omitida_por
  FOREIGN KEY (omitida_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.validacion_pre_entrega DROP CONSTRAINT IF EXISTS fk_validacion_pre_entrega_regla_id;
ALTER TABLE entregas.validacion_pre_entrega
  ADD CONSTRAINT fk_validacion_pre_entrega_regla_id
  FOREIGN KEY (regla_id) REFERENCES entregas.regla_entrega (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.verificacion_cuenta_destino DROP CONSTRAINT IF EXISTS fk_verificacion_cuenta_destino_cuenta_destino_id;
ALTER TABLE entregas.verificacion_cuenta_destino
  ADD CONSTRAINT fk_verificacion_cuenta_destino_cuenta_destino_id
  FOREIGN KEY (cuenta_destino_id) REFERENCES entregas.cuenta_bancaria_beneficiario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE entregas.verificacion_cuenta_destino DROP CONSTRAINT IF EXISTS fk_verificacion_cuenta_destino_revisa_a_id;
ALTER TABLE entregas.verificacion_cuenta_destino
  ADD CONSTRAINT fk_verificacion_cuenta_destino_revisa_a_id
  FOREIGN KEY (revisa_a_id) REFERENCES entregas.verificacion_cuenta_destino (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE entregas.verificacion_cuenta_destino DROP CONSTRAINT IF EXISTS fk_verificacion_cuenta_destino_verificada_por;
ALTER TABLE entregas.verificacion_cuenta_destino
  ADD CONSTRAINT fk_verificacion_cuenta_destino_verificada_por
  FOREIGN KEY (verificada_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;
