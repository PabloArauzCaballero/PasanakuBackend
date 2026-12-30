-- Índices y restricciones de unicidad del módulo 09 — Auditoría, Reportes y Cumplimiento
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE UNIQUE INDEX IF NOT EXISTS uq_bitacora_evento_secuencia_fecha_hora
  ON comun.bitacora_evento (secuencia, fecha_hora);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_entidad
  ON comun.bitacora_evento (entidad);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_entidad_id
  ON comun.bitacora_evento (entidad_id);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_accion
  ON comun.bitacora_evento (accion);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_actor_usuario_id
  ON comun.bitacora_evento (actor_usuario_id);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_correlation_id
  ON comun.bitacora_evento (correlation_id);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_grupo_id
  ON comun.bitacora_evento (grupo_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_bitacora_evento_hash_registro_fecha_hora
  ON comun.bitacora_evento (hash_registro, fecha_hora);

CREATE INDEX IF NOT EXISTS ix_bitacora_evento_fecha_hora
  ON comun.bitacora_evento (fecha_hora);

CREATE INDEX IF NOT EXISTS ix_registro_acceso_datos_usuario_consultor_id
  ON comun.registro_acceso_datos (usuario_consultor_id);

CREATE INDEX IF NOT EXISTS ix_registro_acceso_datos_usuario_afectado_id
  ON comun.registro_acceso_datos (usuario_afectado_id);

CREATE INDEX IF NOT EXISTS ix_registro_acceso_datos_socio_afectado_id
  ON comun.registro_acceso_datos (socio_afectado_id);

CREATE INDEX IF NOT EXISTS ix_registro_acceso_datos_fecha_hora
  ON comun.registro_acceso_datos (fecha_hora);

CREATE UNIQUE INDEX IF NOT EXISTS uq_politica_retencion_entidad
  ON auditoria.politica_retencion (entidad);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ficha_gobierno_tabla_tabla_esquema
  ON auditoria.ficha_gobierno_tabla (tabla, esquema);

CREATE UNIQUE INDEX IF NOT EXISTS uq_revision_columna_tabla_columna_esquema
  ON auditoria.revision_columna (tabla, columna, esquema);

CREATE UNIQUE INDEX IF NOT EXISTS uq_definicion_reporte_nombre
  ON auditoria.definicion_reporte (nombre);

CREATE INDEX IF NOT EXISTS ix_ejecucion_reporte_definicion_id
  ON auditoria.ejecucion_reporte (definicion_id);

CREATE INDEX IF NOT EXISTS ix_ejecucion_reporte_solicitado_por
  ON auditoria.ejecucion_reporte (solicitado_por);

CREATE INDEX IF NOT EXISTS ix_ejecucion_reporte_estado
  ON auditoria.ejecucion_reporte (estado);

CREATE INDEX IF NOT EXISTS ix_exportacion_reporte_ejecucion_id
  ON auditoria.exportacion_reporte (ejecucion_id);

CREATE INDEX IF NOT EXISTS ix_exportacion_reporte_expira_en
  ON auditoria.exportacion_reporte (expira_en);

CREATE INDEX IF NOT EXISTS ix_programacion_reporte_definicion_id
  ON auditoria.programacion_reporte (definicion_id);

CREATE INDEX IF NOT EXISTS ix_programacion_reporte_proxima_ejecucion_en
  ON auditoria.programacion_reporte (proxima_ejecucion_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_definicion_indicador_version_codigo
  ON auditoria.definicion_indicador (version, codigo);

CREATE INDEX IF NOT EXISTS ix_indicador_kpi_definicion_indicador_id
  ON auditoria.indicador_kpi (definicion_indicador_id);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'auditoria' AND c.relname = 'uq_indicador_kpi_dimension_dimension_id_periodo_defini_c77a35'
               AND NOT i.indnullsnotdistinct) THEN
    DROP INDEX auditoria.uq_indicador_kpi_dimension_dimension_id_periodo_defini_c77a35;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_indicador_kpi_dimension_dimension_id_periodo_defini_c77a35
  ON auditoria.indicador_kpi (dimension, dimension_id, periodo, definicion_indicador_id, unidad, cantidad_correcciones, codigo) NULLS NOT DISTINCT;

CREATE INDEX IF NOT EXISTS ix_indicador_publicado_definicion_indicador_id
  ON auditoria.indicador_publicado (definicion_indicador_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_indicador_publicado_unidad_periodo_codigo
  ON auditoria.indicador_publicado (unidad, periodo, codigo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tablero_clave_idempotencia_dueno_id
  ON auditoria.tablero (clave_idempotencia, dueno_id);

CREATE INDEX IF NOT EXISTS ix_tablero_dueno_id
  ON auditoria.tablero (dueno_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tarjeta_de_tablero_codigo_tablero_id
  ON auditoria.tarjeta_de_tablero (codigo, tablero_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_area_de_tablero_area_tablero_id
  ON auditoria.area_de_tablero (area, tablero_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_meta_de_indicador_unidad_periodo_codigo
  ON auditoria.meta_de_indicador (unidad, periodo, codigo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_aviso_de_umbral_codigo_persona_id
  ON auditoria.aviso_de_umbral (codigo, persona_id);

CREATE INDEX IF NOT EXISTS ix_aviso_de_umbral_persona_id
  ON auditoria.aviso_de_umbral (persona_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_aviso_emitido_dia_aviso_de_umbral_id
  ON auditoria.aviso_emitido (dia, aviso_de_umbral_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_indicador_en_curso_unidad_periodo_codigo
  ON auditoria.indicador_en_curso (unidad, periodo, codigo);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'auditoria' AND c.relname = 'uq_indicador_sin_valor_periodo_unidad_codigo'
               AND NOT i.indnullsnotdistinct) THEN
    DROP INDEX auditoria.uq_indicador_sin_valor_periodo_unidad_codigo;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_indicador_sin_valor_periodo_unidad_codigo
  ON auditoria.indicador_sin_valor (periodo, unidad, codigo) NULLS NOT DISTINCT;

CREATE UNIQUE INDEX IF NOT EXISTS uq_umbral_operativo_nivel_kyc_requerido_concepto
  ON catalogo.umbral_operativo (nivel_kyc_requerido, concepto);

CREATE UNIQUE INDEX IF NOT EXISTS uq_catalogo_operativo_codigo
  ON auditoria.catalogo_operativo (codigo);

CREATE INDEX IF NOT EXISTS ix_elemento_catalogo_operativo_catalogo_operativo_id
  ON auditoria.elemento_catalogo_operativo (catalogo_operativo_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_elemento_catalogo_operativo_catalogo_operativo_id_clave
  ON auditoria.elemento_catalogo_operativo (catalogo_operativo_id, clave);

CREATE UNIQUE INDEX IF NOT EXISTS uq_elemento_catalogo_operativo_catalogo_operativo_id_codigo
  ON auditoria.elemento_catalogo_operativo (catalogo_operativo_id, codigo);

CREATE INDEX IF NOT EXISTS ix_solicitud_datos_personales_usuario_id
  ON auditoria.solicitud_datos_personales (usuario_id);

CREATE INDEX IF NOT EXISTS ix_solicitud_datos_personales_estado
  ON auditoria.solicitud_datos_personales (estado);

CREATE INDEX IF NOT EXISTS ix_solicitud_datos_personales_fecha_limite_legal
  ON auditoria.solicitud_datos_personales (fecha_limite_legal);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'auditoria' AND c.relname = 'uq_solicitud_datos_personales_clave_idempotencia'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX auditoria.uq_solicitud_datos_personales_clave_idempotencia;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitud_datos_personales_clave_idempotencia
  ON auditoria.solicitud_datos_personales (clave_idempotencia);

CREATE UNIQUE INDEX IF NOT EXISTS uq_proceso_anonimizacion_usuario_id
  ON auditoria.proceso_anonimizacion (usuario_id);

CREATE INDEX IF NOT EXISTS ix_ticket_soporte_usuario_id
  ON auditoria.ticket_soporte (usuario_id);

CREATE INDEX IF NOT EXISTS ix_ticket_soporte_asignado_a
  ON auditoria.ticket_soporte (asignado_a);

CREATE INDEX IF NOT EXISTS ix_ticket_soporte_estado
  ON auditoria.ticket_soporte (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_incidente_operativo_codigo
  ON auditoria.incidente_operativo (codigo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_disponibilidad_servicio_dia_dia_servicio
  ON auditoria.disponibilidad_servicio_dia (dia, servicio);

CREATE UNIQUE INDEX IF NOT EXISTS uq_grupo_error_cliente_huella
  ON auditoria.grupo_error_cliente (huella);

CREATE INDEX IF NOT EXISTS ix_grupo_error_cliente_estado
  ON auditoria.grupo_error_cliente (estado);

CREATE INDEX IF NOT EXISTS ix_grupo_error_cliente_ultima_vez_en
  ON auditoria.grupo_error_cliente (ultima_vez_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_sesion_error_cliente_grupo_error_cliente_id_version_0c3f89
  ON auditoria.sesion_error_cliente (grupo_error_cliente_id, version_app, sesion_id);

CREATE INDEX IF NOT EXISTS ix_sesion_error_cliente_ultima_vez_en
  ON auditoria.sesion_error_cliente (ultima_vez_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_despliegue_registrado_clave_evento
  ON auditoria.despliegue_registrado (clave_evento);

CREATE INDEX IF NOT EXISTS ix_despliegue_registrado_servicio
  ON auditoria.despliegue_registrado (servicio);

CREATE INDEX IF NOT EXISTS ix_despliegue_registrado_terminado_en
  ON auditoria.despliegue_registrado (terminado_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_respaldo_registrado_clave_evento
  ON auditoria.respaldo_registrado (clave_evento);

CREATE INDEX IF NOT EXISTS ix_respaldo_registrado_sha256
  ON auditoria.respaldo_registrado (sha256);

CREATE INDEX IF NOT EXISTS ix_respaldo_registrado_ocurrido_en
  ON auditoria.respaldo_registrado (ocurrido_en);
