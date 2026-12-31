-- Claves foráneas del módulo 03 — Aportes, Pagos QR y Conciliación
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Se aplican después de crear todas las tablas: el modelo tiene
-- referencias circulares entre módulos.
--
-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene
-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también
-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de
-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el
-- modelo quede corregido al reaplicar.

ALTER TABLE aportes.acceso_para_recargo DROP CONSTRAINT IF EXISTS fk_acceso_para_recargo_usuario_id;
ALTER TABLE aportes.acceso_para_recargo
  ADD CONSTRAINT fk_acceso_para_recargo_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.asiento_contable DROP CONSTRAINT IF EXISTS fk_asiento_contable_asiento_reversa_id;
ALTER TABLE nucleo_financiero.asiento_contable
  ADD CONSTRAINT fk_asiento_contable_asiento_reversa_id
  FOREIGN KEY (asiento_reversa_id) REFERENCES nucleo_financiero.asiento_contable (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.asiento_contable DROP CONSTRAINT IF EXISTS fk_asiento_contable_grupo_id;
ALTER TABLE nucleo_financiero.asiento_contable
  ADD CONSTRAINT fk_asiento_contable_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.asiento_contable DROP CONSTRAINT IF EXISTS fk_asiento_contable_periodo_contable_id;
ALTER TABLE nucleo_financiero.asiento_contable
  ADD CONSTRAINT fk_asiento_contable_periodo_contable_id
  FOREIGN KEY (periodo_contable_id) REFERENCES erp.periodo_contable (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.asiento_contable DROP CONSTRAINT IF EXISTS fk_asiento_contable_registrado_por;
ALTER TABLE nucleo_financiero.asiento_contable
  ADD CONSTRAINT fk_asiento_contable_registrado_por
  FOREIGN KEY (registrado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.caso_contable DROP CONSTRAINT IF EXISTS fk_caso_contable_cerrado_por;
ALTER TABLE nucleo_financiero.caso_contable
  ADD CONSTRAINT fk_caso_contable_cerrado_por
  FOREIGN KEY (cerrado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.caso_contable DROP CONSTRAINT IF EXISTS fk_caso_contable_control_contable_id;
ALTER TABLE nucleo_financiero.caso_contable
  ADD CONSTRAINT fk_caso_contable_control_contable_id
  FOREIGN KEY (control_contable_id) REFERENCES nucleo_financiero.control_contable (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.caso_contable DROP CONSTRAINT IF EXISTS fk_caso_contable_devuelto_por;
ALTER TABLE nucleo_financiero.caso_contable
  ADD CONSTRAINT fk_caso_contable_devuelto_por
  FOREIGN KEY (devuelto_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.caso_contable DROP CONSTRAINT IF EXISTS fk_caso_contable_explicado_por;
ALTER TABLE nucleo_financiero.caso_contable
  ADD CONSTRAINT fk_caso_contable_explicado_por
  FOREIGN KEY (explicado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.cierre_diario DROP CONSTRAINT IF EXISTS fk_cierre_diario_cerrado_por;
ALTER TABLE nucleo_financiero.cierre_diario
  ADD CONSTRAINT fk_cierre_diario_cerrado_por
  FOREIGN KEY (cerrado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.clave_de_pago_cerrada DROP CONSTRAINT IF EXISTS fk_clave_de_pago_cerrada_obligacion_id;
ALTER TABLE aportes.clave_de_pago_cerrada
  ADD CONSTRAINT fk_clave_de_pago_cerrada_obligacion_id
  FOREIGN KEY (obligacion_id) REFERENCES aportes.obligacion_aporte (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.conciliacion DROP CONSTRAINT IF EXISTS fk_conciliacion_conciliado_por;
ALTER TABLE aportes.conciliacion
  ADD CONSTRAINT fk_conciliacion_conciliado_por
  FOREIGN KEY (conciliado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.conciliacion DROP CONSTRAINT IF EXISTS fk_conciliacion_movimiento_bancario_id;
ALTER TABLE aportes.conciliacion
  ADD CONSTRAINT fk_conciliacion_movimiento_bancario_id
  FOREIGN KEY (movimiento_bancario_id) REFERENCES aportes.movimiento_bancario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.conciliacion DROP CONSTRAINT IF EXISTS fk_conciliacion_pago_id;
ALTER TABLE aportes.conciliacion
  ADD CONSTRAINT fk_conciliacion_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.constancia_pago DROP CONSTRAINT IF EXISTS fk_constancia_pago_pago_id;
ALTER TABLE aportes.constancia_pago
  ADD CONSTRAINT fk_constancia_pago_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.corrida_pago_automatico DROP CONSTRAINT IF EXISTS fk_corrida_pago_automatico_inicio_id;
ALTER TABLE aportes.corrida_pago_automatico
  ADD CONSTRAINT fk_corrida_pago_automatico_inicio_id
  FOREIGN KEY (inicio_id) REFERENCES aportes.corrida_pago_automatico (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.cuenta_contable DROP CONSTRAINT IF EXISTS fk_cuenta_contable_cuenta_padre_id;
ALTER TABLE nucleo_financiero.cuenta_contable
  ADD CONSTRAINT fk_cuenta_contable_cuenta_padre_id
  FOREIGN KEY (cuenta_padre_id) REFERENCES nucleo_financiero.cuenta_contable (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.cuenta_contable DROP CONSTRAINT IF EXISTS fk_cuenta_contable_grupo_id;
ALTER TABLE nucleo_financiero.cuenta_contable
  ADD CONSTRAINT fk_cuenta_contable_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.cuenta_contable DROP CONSTRAINT IF EXISTS fk_cuenta_contable_participante_id;
ALTER TABLE nucleo_financiero.cuenta_contable
  ADD CONSTRAINT fk_cuenta_contable_participante_id
  FOREIGN KEY (participante_id) REFERENCES grupos.participante (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.disputa_pago DROP CONSTRAINT IF EXISTS fk_disputa_pago_pago_id;
ALTER TABLE aportes.disputa_pago
  ADD CONSTRAINT fk_disputa_pago_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.enlace_pago_rapido DROP CONSTRAINT IF EXISTS fk_enlace_pago_rapido_orden_cobro_id;
ALTER TABLE aportes.enlace_pago_rapido
  ADD CONSTRAINT fk_enlace_pago_rapido_orden_cobro_id
  FOREIGN KEY (orden_cobro_id) REFERENCES aportes.orden_cobro (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.enlace_pago_rapido DROP CONSTRAINT IF EXISTS fk_enlace_pago_rapido_token_id;
ALTER TABLE aportes.enlace_pago_rapido
  ADD CONSTRAINT fk_enlace_pago_rapido_token_id
  FOREIGN KEY (token_id) REFERENCES identidad.token_verificacion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.excepcion_conciliacion DROP CONSTRAINT IF EXISTS fk_excepcion_conciliacion_asignada_a;
ALTER TABLE aportes.excepcion_conciliacion
  ADD CONSTRAINT fk_excepcion_conciliacion_asignada_a
  FOREIGN KEY (asignada_a) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.excepcion_conciliacion DROP CONSTRAINT IF EXISTS fk_excepcion_conciliacion_conciliacion_id;
ALTER TABLE aportes.excepcion_conciliacion
  ADD CONSTRAINT fk_excepcion_conciliacion_conciliacion_id
  FOREIGN KEY (conciliacion_id) REFERENCES aportes.conciliacion (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.extracto_bancario DROP CONSTRAINT IF EXISTS fk_extracto_bancario_importado_por;
ALTER TABLE aportes.extracto_bancario
  ADD CONSTRAINT fk_extracto_bancario_importado_por
  FOREIGN KEY (importado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.extracto_bancario DROP CONSTRAINT IF EXISTS fk_extracto_bancario_proveedor_id;
ALTER TABLE aportes.extracto_bancario
  ADD CONSTRAINT fk_extracto_bancario_proveedor_id
  FOREIGN KEY (proveedor_id) REFERENCES aportes.proveedor_pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.historial_estado_pago DROP CONSTRAINT IF EXISTS fk_historial_estado_pago_pago_id;
ALTER TABLE aportes.historial_estado_pago
  ADD CONSTRAINT fk_historial_estado_pago_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.historial_estado_reembolso DROP CONSTRAINT IF EXISTS fk_historial_estado_reembolso_ejecutado_por;
ALTER TABLE aportes.historial_estado_reembolso
  ADD CONSTRAINT fk_historial_estado_reembolso_ejecutado_por
  FOREIGN KEY (ejecutado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.historial_estado_reembolso DROP CONSTRAINT IF EXISTS fk_historial_estado_reembolso_reembolso_id;
ALTER TABLE aportes.historial_estado_reembolso
  ADD CONSTRAINT fk_historial_estado_reembolso_reembolso_id
  FOREIGN KEY (reembolso_id) REFERENCES aportes.reembolso (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.historial_estado_webhook DROP CONSTRAINT IF EXISTS fk_historial_estado_webhook_pago_id;
ALTER TABLE aportes.historial_estado_webhook
  ADD CONSTRAINT fk_historial_estado_webhook_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.intento_pago DROP CONSTRAINT IF EXISTS fk_intento_pago_orden_cobro_id;
ALTER TABLE aportes.intento_pago
  ADD CONSTRAINT fk_intento_pago_orden_cobro_id
  FOREIGN KEY (orden_cobro_id) REFERENCES aportes.orden_cobro (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.movimiento_bancario DROP CONSTRAINT IF EXISTS fk_movimiento_bancario_extracto_id;
ALTER TABLE aportes.movimiento_bancario
  ADD CONSTRAINT fk_movimiento_bancario_extracto_id
  FOREIGN KEY (extracto_id) REFERENCES aportes.extracto_bancario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.movimiento_contable DROP CONSTRAINT IF EXISTS fk_movimiento_contable_asiento_id;
ALTER TABLE nucleo_financiero.movimiento_contable
  ADD CONSTRAINT fk_movimiento_contable_asiento_id
  FOREIGN KEY (asiento_id) REFERENCES nucleo_financiero.asiento_contable (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.movimiento_contable DROP CONSTRAINT IF EXISTS fk_movimiento_contable_cuenta_id;
ALTER TABLE nucleo_financiero.movimiento_contable
  ADD CONSTRAINT fk_movimiento_contable_cuenta_id
  FOREIGN KEY (cuenta_id) REFERENCES nucleo_financiero.cuenta_contable (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_cupo_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_cupo_id
  FOREIGN KEY (cupo_id) REFERENCES grupos.cupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_grupo_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_obligacion_origen_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_obligacion_origen_id
  FOREIGN KEY (obligacion_origen_id) REFERENCES aportes.obligacion_aporte (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_participante_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_participante_id
  FOREIGN KEY (participante_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_periodo_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_periodo_id
  FOREIGN KEY (periodo_id) REFERENCES grupos.periodo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_plan_regularizacion_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_plan_regularizacion_id
  FOREIGN KEY (plan_regularizacion_id) REFERENCES aportes.plan_regularizacion (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.obligacion_aporte DROP CONSTRAINT IF EXISTS fk_obligacion_aporte_politica_mora_id;
ALTER TABLE aportes.obligacion_aporte
  ADD CONSTRAINT fk_obligacion_aporte_politica_mora_id
  FOREIGN KEY (politica_mora_id) REFERENCES aportes.politica_mora (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.orden_cobro DROP CONSTRAINT IF EXISTS fk_orden_cobro_obligacion_id;
ALTER TABLE aportes.orden_cobro
  ADD CONSTRAINT fk_orden_cobro_obligacion_id
  FOREIGN KEY (obligacion_id) REFERENCES aportes.obligacion_aporte (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.orden_cobro DROP CONSTRAINT IF EXISTS fk_orden_cobro_proveedor_id;
ALTER TABLE aportes.orden_cobro
  ADD CONSTRAINT fk_orden_cobro_proveedor_id
  FOREIGN KEY (proveedor_id) REFERENCES aportes.proveedor_pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS fk_pago_intento_pago_id;
ALTER TABLE aportes.pago
  ADD CONSTRAINT fk_pago_intento_pago_id
  FOREIGN KEY (intento_pago_id) REFERENCES aportes.intento_pago (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS fk_pago_obligacion_id;
ALTER TABLE aportes.pago
  ADD CONSTRAINT fk_pago_obligacion_id
  FOREIGN KEY (obligacion_id) REFERENCES aportes.obligacion_aporte (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS fk_pago_proveedor_id;
ALTER TABLE aportes.pago
  ADD CONSTRAINT fk_pago_proveedor_id
  FOREIGN KEY (proveedor_id) REFERENCES aportes.proveedor_pago (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.pago DROP CONSTRAINT IF EXISTS fk_pago_registrado_por;
ALTER TABLE aportes.pago
  ADD CONSTRAINT fk_pago_registrado_por
  FOREIGN KEY (registrado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.pago_sin_aplicar DROP CONSTRAINT IF EXISTS fk_pago_sin_aplicar_obligacion_id;
ALTER TABLE aportes.pago_sin_aplicar
  ADD CONSTRAINT fk_pago_sin_aplicar_obligacion_id
  FOREIGN KEY (obligacion_id) REFERENCES aportes.obligacion_aporte (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.pago_sin_aplicar DROP CONSTRAINT IF EXISTS fk_pago_sin_aplicar_orden_cobro_id;
ALTER TABLE aportes.pago_sin_aplicar
  ADD CONSTRAINT fk_pago_sin_aplicar_orden_cobro_id
  FOREIGN KEY (orden_cobro_id) REFERENCES aportes.orden_cobro (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.pago_sin_aplicar DROP CONSTRAINT IF EXISTS fk_pago_sin_aplicar_pago_id;
ALTER TABLE aportes.pago_sin_aplicar
  ADD CONSTRAINT fk_pago_sin_aplicar_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.pago_sin_aplicar DROP CONSTRAINT IF EXISTS fk_pago_sin_aplicar_proveedor_id;
ALTER TABLE aportes.pago_sin_aplicar
  ADD CONSTRAINT fk_pago_sin_aplicar_proveedor_id
  FOREIGN KEY (proveedor_id) REFERENCES aportes.proveedor_pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.paso_caso_contable DROP CONSTRAINT IF EXISTS fk_paso_caso_contable_caso_contable_id;
ALTER TABLE nucleo_financiero.paso_caso_contable
  ADD CONSTRAINT fk_paso_caso_contable_caso_contable_id
  FOREIGN KEY (caso_contable_id) REFERENCES nucleo_financiero.caso_contable (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.paso_caso_contable DROP CONSTRAINT IF EXISTS fk_paso_caso_contable_hecho_por;
ALTER TABLE nucleo_financiero.paso_caso_contable
  ADD CONSTRAINT fk_paso_caso_contable_hecho_por
  FOREIGN KEY (hecho_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.plan_regularizacion DROP CONSTRAINT IF EXISTS fk_plan_regularizacion_aprobado_por;
ALTER TABLE aportes.plan_regularizacion
  ADD CONSTRAINT fk_plan_regularizacion_aprobado_por
  FOREIGN KEY (aprobado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.plan_regularizacion DROP CONSTRAINT IF EXISTS fk_plan_regularizacion_participante_id;
ALTER TABLE aportes.plan_regularizacion
  ADD CONSTRAINT fk_plan_regularizacion_participante_id
  FOREIGN KEY (participante_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.politica_mora DROP CONSTRAINT IF EXISTS fk_politica_mora_grupo_id;
ALTER TABLE aportes.politica_mora
  ADD CONSTRAINT fk_politica_mora_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.preferencia_pago_automatico DROP CONSTRAINT IF EXISTS fk_preferencia_pago_automatico_participante_id;
ALTER TABLE aportes.preferencia_pago_automatico
  ADD CONSTRAINT fk_preferencia_pago_automatico_participante_id
  FOREIGN KEY (participante_id) REFERENCES grupos.participante (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.proveedor_pago DROP CONSTRAINT IF EXISTS fk_proveedor_pago_activado_por;
ALTER TABLE aportes.proveedor_pago
  ADD CONSTRAINT fk_proveedor_pago_activado_por
  FOREIGN KEY (activado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.proveedor_pago DROP CONSTRAINT IF EXISTS fk_proveedor_pago_creado_por;
ALTER TABLE aportes.proveedor_pago
  ADD CONSTRAINT fk_proveedor_pago_creado_por
  FOREIGN KEY (creado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.proveedor_pago DROP CONSTRAINT IF EXISTS fk_proveedor_pago_rechazado_por;
ALTER TABLE aportes.proveedor_pago
  ADD CONSTRAINT fk_proveedor_pago_rechazado_por
  FOREIGN KEY (rechazado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.qr_cobro DROP CONSTRAINT IF EXISTS fk_qr_cobro_orden_cobro_id;
ALTER TABLE aportes.qr_cobro
  ADD CONSTRAINT fk_qr_cobro_orden_cobro_id
  FOREIGN KEY (orden_cobro_id) REFERENCES aportes.orden_cobro (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.reembolso DROP CONSTRAINT IF EXISTS fk_reembolso_aprobado_por;
ALTER TABLE aportes.reembolso
  ADD CONSTRAINT fk_reembolso_aprobado_por
  FOREIGN KEY (aprobado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.reembolso DROP CONSTRAINT IF EXISTS fk_reembolso_pago_id;
ALTER TABLE aportes.reembolso
  ADD CONSTRAINT fk_reembolso_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.reembolso DROP CONSTRAINT IF EXISTS fk_reembolso_solicitado_por;
ALTER TABLE aportes.reembolso
  ADD CONSTRAINT fk_reembolso_solicitado_por
  FOREIGN KEY (solicitado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.resolucion_pago_sin_aplicar DROP CONSTRAINT IF EXISTS fk_resolucion_pago_sin_aplicar_pago_sin_aplicar_id;
ALTER TABLE aportes.resolucion_pago_sin_aplicar
  ADD CONSTRAINT fk_resolucion_pago_sin_aplicar_pago_sin_aplicar_id
  FOREIGN KEY (pago_sin_aplicar_id) REFERENCES aportes.pago_sin_aplicar (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE nucleo_financiero.resultado_control_contable DROP CONSTRAINT IF EXISTS fk_resultado_control_contable_control_contable_id;
ALTER TABLE nucleo_financiero.resultado_control_contable
  ADD CONSTRAINT fk_resultado_control_contable_control_contable_id
  FOREIGN KEY (control_contable_id) REFERENCES nucleo_financiero.control_contable (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE aportes.webhook_pasarela DROP CONSTRAINT IF EXISTS fk_webhook_pasarela_pago_id;
ALTER TABLE aportes.webhook_pasarela
  ADD CONSTRAINT fk_webhook_pasarela_pago_id
  FOREIGN KEY (pago_id) REFERENCES aportes.pago (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE aportes.webhook_pasarela DROP CONSTRAINT IF EXISTS fk_webhook_pasarela_proveedor_id;
ALTER TABLE aportes.webhook_pasarela
  ADD CONSTRAINT fk_webhook_pasarela_proveedor_id
  FOREIGN KEY (proveedor_id) REFERENCES aportes.proveedor_pago (id) ON DELETE RESTRICT ON UPDATE CASCADE;
