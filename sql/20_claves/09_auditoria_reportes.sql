-- Claves foráneas del módulo 09 — Auditoría, Reportes y Cumplimiento
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- Se aplican después de crear todas las tablas: el modelo tiene
-- referencias circulares entre módulos.
--
-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene
-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también
-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de
-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el
-- modelo quede corregido al reaplicar.

ALTER TABLE auditoria.area_de_tablero DROP CONSTRAINT IF EXISTS fk_area_de_tablero_tablero_id;
ALTER TABLE auditoria.area_de_tablero
  ADD CONSTRAINT fk_area_de_tablero_tablero_id
  FOREIGN KEY (tablero_id) REFERENCES auditoria.tablero (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.aviso_emitido DROP CONSTRAINT IF EXISTS fk_aviso_emitido_aviso_de_umbral_id;
ALTER TABLE auditoria.aviso_emitido
  ADD CONSTRAINT fk_aviso_emitido_aviso_de_umbral_id
  FOREIGN KEY (aviso_de_umbral_id) REFERENCES auditoria.aviso_de_umbral (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE comun.bitacora_evento DROP CONSTRAINT IF EXISTS fk_bitacora_evento_actor_usuario_id;
ALTER TABLE comun.bitacora_evento
  ADD CONSTRAINT fk_bitacora_evento_actor_usuario_id
  FOREIGN KEY (actor_usuario_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE comun.bitacora_evento DROP CONSTRAINT IF EXISTS fk_bitacora_evento_grupo_id;
ALTER TABLE comun.bitacora_evento
  ADD CONSTRAINT fk_bitacora_evento_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE comun.bitacora_evento DROP CONSTRAINT IF EXISTS fk_bitacora_evento_suplantando_a_usuario_id;
ALTER TABLE comun.bitacora_evento
  ADD CONSTRAINT fk_bitacora_evento_suplantando_a_usuario_id
  FOREIGN KEY (suplantando_a_usuario_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.ejecucion_reporte DROP CONSTRAINT IF EXISTS fk_ejecucion_reporte_definicion_id;
ALTER TABLE auditoria.ejecucion_reporte
  ADD CONSTRAINT fk_ejecucion_reporte_definicion_id
  FOREIGN KEY (definicion_id) REFERENCES auditoria.definicion_reporte (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.ejecucion_reporte DROP CONSTRAINT IF EXISTS fk_ejecucion_reporte_grupo_id;
ALTER TABLE auditoria.ejecucion_reporte
  ADD CONSTRAINT fk_ejecucion_reporte_grupo_id
  FOREIGN KEY (grupo_id) REFERENCES grupos.grupo (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.ejecucion_reporte DROP CONSTRAINT IF EXISTS fk_ejecucion_reporte_solicitado_por;
ALTER TABLE auditoria.ejecucion_reporte
  ADD CONSTRAINT fk_ejecucion_reporte_solicitado_por
  FOREIGN KEY (solicitado_por) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.elemento_catalogo_operativo DROP CONSTRAINT IF EXISTS fk_elemento_catalogo_operativo_actualizado_por;
ALTER TABLE auditoria.elemento_catalogo_operativo
  ADD CONSTRAINT fk_elemento_catalogo_operativo_actualizado_por
  FOREIGN KEY (actualizado_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.elemento_catalogo_operativo DROP CONSTRAINT IF EXISTS fk_elemento_catalogo_operativo_catalogo_operativo_id;
ALTER TABLE auditoria.elemento_catalogo_operativo
  ADD CONSTRAINT fk_elemento_catalogo_operativo_catalogo_operativo_id
  FOREIGN KEY (catalogo_operativo_id) REFERENCES auditoria.catalogo_operativo (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.exportacion_reporte DROP CONSTRAINT IF EXISTS fk_exportacion_reporte_ejecucion_id;
ALTER TABLE auditoria.exportacion_reporte
  ADD CONSTRAINT fk_exportacion_reporte_ejecucion_id
  FOREIGN KEY (ejecucion_id) REFERENCES auditoria.ejecucion_reporte (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.ficha_gobierno_tabla DROP CONSTRAINT IF EXISTS fk_ficha_gobierno_tabla_politica_retencion_id;
ALTER TABLE auditoria.ficha_gobierno_tabla
  ADD CONSTRAINT fk_ficha_gobierno_tabla_politica_retencion_id
  FOREIGN KEY (politica_retencion_id) REFERENCES auditoria.politica_retencion (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.indicador_kpi DROP CONSTRAINT IF EXISTS fk_indicador_kpi_definicion_indicador_id;
ALTER TABLE auditoria.indicador_kpi
  ADD CONSTRAINT fk_indicador_kpi_definicion_indicador_id
  FOREIGN KEY (definicion_indicador_id) REFERENCES auditoria.definicion_indicador (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.indicador_publicado DROP CONSTRAINT IF EXISTS fk_indicador_publicado_definicion_indicador_id;
ALTER TABLE auditoria.indicador_publicado
  ADD CONSTRAINT fk_indicador_publicado_definicion_indicador_id
  FOREIGN KEY (definicion_indicador_id) REFERENCES auditoria.definicion_indicador (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.proceso_anonimizacion DROP CONSTRAINT IF EXISTS fk_proceso_anonimizacion_solicitud_id;
ALTER TABLE auditoria.proceso_anonimizacion
  ADD CONSTRAINT fk_proceso_anonimizacion_solicitud_id
  FOREIGN KEY (solicitud_id) REFERENCES auditoria.solicitud_datos_personales (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.proceso_anonimizacion DROP CONSTRAINT IF EXISTS fk_proceso_anonimizacion_usuario_id;
ALTER TABLE auditoria.proceso_anonimizacion
  ADD CONSTRAINT fk_proceso_anonimizacion_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.programacion_reporte DROP CONSTRAINT IF EXISTS fk_programacion_reporte_definicion_id;
ALTER TABLE auditoria.programacion_reporte
  ADD CONSTRAINT fk_programacion_reporte_definicion_id
  FOREIGN KEY (definicion_id) REFERENCES auditoria.definicion_reporte (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE comun.registro_acceso_datos DROP CONSTRAINT IF EXISTS fk_registro_acceso_datos_usuario_afectado_id;
ALTER TABLE comun.registro_acceso_datos
  ADD CONSTRAINT fk_registro_acceso_datos_usuario_afectado_id
  FOREIGN KEY (usuario_afectado_id) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE comun.registro_acceso_datos DROP CONSTRAINT IF EXISTS fk_registro_acceso_datos_usuario_consultor_id;
ALTER TABLE comun.registro_acceso_datos
  ADD CONSTRAINT fk_registro_acceso_datos_usuario_consultor_id
  FOREIGN KEY (usuario_consultor_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.sesion_error_cliente DROP CONSTRAINT IF EXISTS fk_sesion_error_cliente_grupo_error_cliente_id;
ALTER TABLE auditoria.sesion_error_cliente
  ADD CONSTRAINT fk_sesion_error_cliente_grupo_error_cliente_id
  FOREIGN KEY (grupo_error_cliente_id) REFERENCES auditoria.grupo_error_cliente (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.solicitud_datos_personales DROP CONSTRAINT IF EXISTS fk_solicitud_datos_personales_atendida_por;
ALTER TABLE auditoria.solicitud_datos_personales
  ADD CONSTRAINT fk_solicitud_datos_personales_atendida_por
  FOREIGN KEY (atendida_por) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.solicitud_datos_personales DROP CONSTRAINT IF EXISTS fk_solicitud_datos_personales_usuario_id;
ALTER TABLE auditoria.solicitud_datos_personales
  ADD CONSTRAINT fk_solicitud_datos_personales_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.tarjeta_de_tablero DROP CONSTRAINT IF EXISTS fk_tarjeta_de_tablero_tablero_id;
ALTER TABLE auditoria.tarjeta_de_tablero
  ADD CONSTRAINT fk_tarjeta_de_tablero_tablero_id
  FOREIGN KEY (tablero_id) REFERENCES auditoria.tablero (id) ON DELETE RESTRICT ON UPDATE CASCADE;

ALTER TABLE auditoria.ticket_soporte DROP CONSTRAINT IF EXISTS fk_ticket_soporte_asignado_a;
ALTER TABLE auditoria.ticket_soporte
  ADD CONSTRAINT fk_ticket_soporte_asignado_a
  FOREIGN KEY (asignado_a) REFERENCES identidad.usuario (id) ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE auditoria.ticket_soporte DROP CONSTRAINT IF EXISTS fk_ticket_soporte_usuario_id;
ALTER TABLE auditoria.ticket_soporte
  ADD CONSTRAINT fk_ticket_soporte_usuario_id
  FOREIGN KEY (usuario_id) REFERENCES identidad.usuario (id) ON DELETE RESTRICT ON UPDATE CASCADE;
