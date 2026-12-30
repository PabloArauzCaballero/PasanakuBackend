-- Índices y restricciones de unicidad del módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE UNIQUE INDEX IF NOT EXISTS uq_matriz_riesgo_lft_dimension_factor_version
  ON cumplimiento.matriz_riesgo_lft (dimension, factor, version);

CREATE INDEX IF NOT EXISTS ix_factor_riesgo_evaluado_usuario_id
  ON cumplimiento.factor_riesgo_evaluado (usuario_id);

CREATE INDEX IF NOT EXISTS ix_calificacion_riesgo_cliente_usuario_id
  ON cumplimiento.calificacion_riesgo_cliente (usuario_id);

CREATE INDEX IF NOT EXISTS ix_calificacion_riesgo_cliente_nivel
  ON cumplimiento.calificacion_riesgo_cliente (nivel);

CREATE INDEX IF NOT EXISTS ix_calificacion_riesgo_cliente_proxima_revision
  ON cumplimiento.calificacion_riesgo_cliente (proxima_revision);

CREATE INDEX IF NOT EXISTS ix_debida_diligencia_usuario_id
  ON cumplimiento.debida_diligencia (usuario_id);

CREATE INDEX IF NOT EXISTS ix_debida_diligencia_tipo
  ON cumplimiento.debida_diligencia (tipo);

CREATE INDEX IF NOT EXISTS ix_debida_diligencia_estado
  ON cumplimiento.debida_diligencia (estado);

CREATE INDEX IF NOT EXISTS ix_debida_diligencia_vence_en
  ON cumplimiento.debida_diligencia (vence_en);

CREATE INDEX IF NOT EXISTS ix_perfil_transaccional_usuario_id
  ON cumplimiento.perfil_transaccional (usuario_id);

CREATE INDEX IF NOT EXISTS ix_desvio_perfil_usuario_id
  ON cumplimiento.desvio_perfil (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_desvio_perfil_usuario_id_periodo
  ON cumplimiento.desvio_perfil (usuario_id, periodo);

CREATE INDEX IF NOT EXISTS ix_desvio_perfil_desvio_porcentual
  ON cumplimiento.desvio_perfil (desvio_porcentual);

CREATE INDEX IF NOT EXISTS ix_desvio_perfil_estado
  ON cumplimiento.desvio_perfil (estado);

CREATE INDEX IF NOT EXISTS ix_declaracion_pep_usuario_id
  ON cumplimiento.declaracion_pep (usuario_id);

CREATE INDEX IF NOT EXISTS ix_declaracion_pep_es_pep
  ON cumplimiento.declaracion_pep (es_pep);

CREATE INDEX IF NOT EXISTS ix_beneficiario_final_usuario_id
  ON cumplimiento.beneficiario_final (usuario_id);

CREATE INDEX IF NOT EXISTS ix_declaracion_origen_fondos_usuario_id
  ON cumplimiento.declaracion_origen_fondos (usuario_id);

CREATE INDEX IF NOT EXISTS ix_revision_periodica_kyc_usuario_id
  ON cumplimiento.revision_periodica_kyc (usuario_id);

CREATE INDEX IF NOT EXISTS ix_revision_periodica_kyc_fecha_programada
  ON cumplimiento.revision_periodica_kyc (fecha_programada);

CREATE INDEX IF NOT EXISTS ix_revision_periodica_kyc_estado
  ON cumplimiento.revision_periodica_kyc (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_expediente_cliente_usuario_id
  ON cumplimiento.expediente_cliente (usuario_id);

CREATE INDEX IF NOT EXISTS ix_expediente_cliente_retencion_hasta
  ON cumplimiento.expediente_cliente (retencion_hasta);

CREATE UNIQUE INDEX IF NOT EXISTS uq_regla_monitoreo_lft_codigo
  ON cumplimiento.regla_monitoreo_lft (codigo);

CREATE INDEX IF NOT EXISTS ix_regla_monitoreo_lft_activa
  ON cumplimiento.regla_monitoreo_lft (activa);

CREATE INDEX IF NOT EXISTS ix_alerta_monitoreo_lft_regla_monitoreo_id
  ON cumplimiento.alerta_monitoreo_lft (regla_monitoreo_id);

CREATE INDEX IF NOT EXISTS ix_alerta_monitoreo_lft_usuario_id
  ON cumplimiento.alerta_monitoreo_lft (usuario_id);

CREATE INDEX IF NOT EXISTS ix_alerta_monitoreo_lft_severidad
  ON cumplimiento.alerta_monitoreo_lft (severidad);

CREATE INDEX IF NOT EXISTS ix_alerta_monitoreo_lft_estado
  ON cumplimiento.alerta_monitoreo_lft (estado);

CREATE INDEX IF NOT EXISTS ix_alerta_monitoreo_lft_detectada_en
  ON cumplimiento.alerta_monitoreo_lft (detectada_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_caso_investigacion_lft_codigo
  ON cumplimiento.caso_investigacion_lft (codigo);

CREATE INDEX IF NOT EXISTS ix_caso_investigacion_lft_usuario_id
  ON cumplimiento.caso_investigacion_lft (usuario_id);

CREATE INDEX IF NOT EXISTS ix_caso_investigacion_lft_estado
  ON cumplimiento.caso_investigacion_lft (estado);

CREATE INDEX IF NOT EXISTS ix_caso_investigacion_lft_plazo_limite
  ON cumplimiento.caso_investigacion_lft (plazo_limite);

CREATE UNIQUE INDEX IF NOT EXISTS uq_umbral_reporte_uif_concepto_operacion_es_acumulado__6ac35e
  ON catalogo.umbral_reporte_uif (concepto_operacion, es_acumulado, vigente_desde, formulario);

CREATE INDEX IF NOT EXISTS ix_umbral_reporte_uif_activo
  ON catalogo.umbral_reporte_uif (activo);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_usuario_id
  ON cumplimiento.registro_operacion_relevante (usuario_id);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_transaccion_id
  ON cumplimiento.registro_operacion_relevante (transaccion_id);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_umbral_reporte_id
  ON cumplimiento.registro_operacion_relevante (umbral_reporte_id);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_formulario
  ON cumplimiento.registro_operacion_relevante (formulario);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_monto_equivalente_usd
  ON cumplimiento.registro_operacion_relevante (monto_equivalente_usd);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_periodo_remision
  ON cumplimiento.registro_operacion_relevante (periodo_remision);

CREATE INDEX IF NOT EXISTS ix_registro_operacion_relevante_fecha_operacion
  ON cumplimiento.registro_operacion_relevante (fecha_operacion);

CREATE UNIQUE INDEX IF NOT EXISTS uq_operacion_evaluada_uif_transaccion_id
  ON cumplimiento.operacion_evaluada_uif (transaccion_id);

CREATE INDEX IF NOT EXISTS ix_operacion_evaluada_uif_secuencia
  ON cumplimiento.operacion_evaluada_uif (secuencia);

CREATE INDEX IF NOT EXISTS ix_operacion_evaluada_uif_usuario_id
  ON cumplimiento.operacion_evaluada_uif (usuario_id);

CREATE INDEX IF NOT EXISTS ix_operacion_evaluada_uif_cotizacion_id
  ON cumplimiento.operacion_evaluada_uif (cotizacion_id);

CREATE INDEX IF NOT EXISTS ix_operacion_evaluada_uif_fecha_operacion
  ON cumplimiento.operacion_evaluada_uif (fecha_operacion);

CREATE INDEX IF NOT EXISTS ix_operacion_evaluada_uif_estado
  ON cumplimiento.operacion_evaluada_uif (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_medicion_corregida_uif_cotizacion_anterior_id_transaccion_id
  ON cumplimiento.medicion_corregida_uif (cotizacion_anterior_id, transaccion_id);

CREATE INDEX IF NOT EXISTS ix_medicion_corregida_uif_usuario_id
  ON cumplimiento.medicion_corregida_uif (usuario_id);

CREATE INDEX IF NOT EXISTS ix_medicion_corregida_uif_corregida_en
  ON cumplimiento.medicion_corregida_uif (corregida_en);

CREATE INDEX IF NOT EXISTS ix_formulario_medido_de_nuevo_uif_registro_operacion_id
  ON cumplimiento.formulario_medido_de_nuevo_uif (registro_operacion_id);

CREATE INDEX IF NOT EXISTS ix_formulario_medido_de_nuevo_uif_medido_en
  ON cumplimiento.formulario_medido_de_nuevo_uif (medido_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_catalogo_reporte_regulatorio_codigo
  ON cumplimiento.catalogo_reporte_regulatorio (codigo);

CREATE INDEX IF NOT EXISTS ix_catalogo_reporte_regulatorio_organismo
  ON cumplimiento.catalogo_reporte_regulatorio (organismo);

CREATE INDEX IF NOT EXISTS ix_reporte_regulatorio_catalogo_reporte_id
  ON cumplimiento.reporte_regulatorio (catalogo_reporte_id);

CREATE INDEX IF NOT EXISTS ix_reporte_regulatorio_estado
  ON cumplimiento.reporte_regulatorio (estado);

CREATE INDEX IF NOT EXISTS ix_reporte_regulatorio_fecha_limite
  ON cumplimiento.reporte_regulatorio (fecha_limite);

CREATE INDEX IF NOT EXISTS ix_registro_en_reporte_reporte_regulatorio_id
  ON cumplimiento.registro_en_reporte (reporte_regulatorio_id);

CREATE INDEX IF NOT EXISTS ix_registro_en_reporte_registro_operacion_id
  ON cumplimiento.registro_en_reporte (registro_operacion_id);

CREATE INDEX IF NOT EXISTS ix_envio_regulatorio_reporte_regulatorio_id
  ON cumplimiento.envio_regulatorio (reporte_regulatorio_id);

CREATE INDEX IF NOT EXISTS ix_envio_regulatorio_fecha_envio
  ON cumplimiento.envio_regulatorio (fecha_envio);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'cumplimiento' AND c.relname = 'uq_envio_regulatorio_numero_constancia'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX cumplimiento.uq_envio_regulatorio_numero_constancia;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_envio_regulatorio_numero_constancia
  ON cumplimiento.envio_regulatorio (numero_constancia);

CREATE INDEX IF NOT EXISTS ix_envio_regulatorio_estado
  ON cumplimiento.envio_regulatorio (estado);

CREATE INDEX IF NOT EXISTS ix_observacion_regulatoria_tipo
  ON cumplimiento.observacion_regulatoria (tipo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_observacion_regulatoria_numero_documento
  ON cumplimiento.observacion_regulatoria (numero_documento);

CREATE INDEX IF NOT EXISTS ix_observacion_regulatoria_plazo_respuesta
  ON cumplimiento.observacion_regulatoria (plazo_respuesta);

CREATE INDEX IF NOT EXISTS ix_observacion_regulatoria_estado
  ON cumplimiento.observacion_regulatoria (estado);

CREATE INDEX IF NOT EXISTS ix_requerimiento_autoridad_autoridad
  ON cumplimiento.requerimiento_autoridad (autoridad);

CREATE UNIQUE INDEX IF NOT EXISTS uq_requerimiento_autoridad_numero_oficio
  ON cumplimiento.requerimiento_autoridad (numero_oficio);

CREATE INDEX IF NOT EXISTS ix_requerimiento_autoridad_plazo_respuesta
  ON cumplimiento.requerimiento_autoridad (plazo_respuesta);

CREATE INDEX IF NOT EXISTS ix_requerimiento_autoridad_estado
  ON cumplimiento.requerimiento_autoridad (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_contrato_adhesion_version_codigo
  ON cumplimiento.contrato_adhesion (version, codigo);

CREATE INDEX IF NOT EXISTS ix_contrato_adhesion_tipo
  ON cumplimiento.contrato_adhesion (tipo);

CREATE INDEX IF NOT EXISTS ix_aceptacion_contrato_contrato_adhesion_id
  ON cumplimiento.aceptacion_contrato (contrato_adhesion_id);

CREATE INDEX IF NOT EXISTS ix_aceptacion_contrato_usuario_id
  ON cumplimiento.aceptacion_contrato (usuario_id);

CREATE INDEX IF NOT EXISTS ix_documento_publicado_tipo
  ON cumplimiento.documento_publicado (tipo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_punto_reclamo_codigo
  ON cumplimiento.punto_reclamo (codigo);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_usuario_id
  ON cumplimiento.reclamo_cliente (usuario_id);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_categoria
  ON cumplimiento.reclamo_cliente (categoria);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_estado
  ON cumplimiento.reclamo_cliente (estado);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_fecha_ingreso
  ON cumplimiento.reclamo_cliente (fecha_ingreso);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_plazo_respuesta
  ON cumplimiento.reclamo_cliente (plazo_respuesta);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_incluido_en_reporte_mensual
  ON cumplimiento.reclamo_cliente (incluido_en_reporte_mensual);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'cumplimiento' AND c.relname = 'uq_reclamo_cliente_clave_idempotencia'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX cumplimiento.uq_reclamo_cliente_clave_idempotencia;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_reclamo_cliente_clave_idempotencia
  ON cumplimiento.reclamo_cliente (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_reclamo_cliente_conservar_hasta
  ON cumplimiento.reclamo_cliente (conservar_hasta);

CREATE INDEX IF NOT EXISTS ix_instancia_reclamo_reclamo_id
  ON cumplimiento.instancia_reclamo (reclamo_id);

CREATE INDEX IF NOT EXISTS ix_tarea_de_reclamo_reclamo_id
  ON cumplimiento.tarea_de_reclamo (reclamo_id);

CREATE INDEX IF NOT EXISTS ix_tarea_de_reclamo_vence_en
  ON cumplimiento.tarea_de_reclamo (vence_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_evento_riesgo_operativo_codigo
  ON cumplimiento.evento_riesgo_operativo (codigo);

CREATE INDEX IF NOT EXISTS ix_evento_riesgo_operativo_categoria_evento
  ON cumplimiento.evento_riesgo_operativo (categoria_evento);

CREATE INDEX IF NOT EXISTS ix_evento_riesgo_operativo_factor_riesgo
  ON cumplimiento.evento_riesgo_operativo (factor_riesgo);

CREATE INDEX IF NOT EXISTS ix_evento_riesgo_operativo_reportado_central_riesgo_operativo
  ON cumplimiento.evento_riesgo_operativo (reportado_central_riesgo_operativo);

CREATE INDEX IF NOT EXISTS ix_evento_riesgo_operativo_fecha_ocurrencia
  ON cumplimiento.evento_riesgo_operativo (fecha_ocurrencia);

CREATE INDEX IF NOT EXISTS ix_evento_riesgo_operativo_estado
  ON cumplimiento.evento_riesgo_operativo (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_control_interno_codigo
  ON cumplimiento.control_interno (codigo);

CREATE INDEX IF NOT EXISTS ix_control_interno_proceso
  ON cumplimiento.control_interno (proceso);

CREATE INDEX IF NOT EXISTS ix_control_interno_activo
  ON cumplimiento.control_interno (activo);

CREATE INDEX IF NOT EXISTS ix_prueba_control_control_id
  ON cumplimiento.prueba_control (control_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_prueba_control_control_id_periodo
  ON cumplimiento.prueba_control (control_id, periodo);

CREATE INDEX IF NOT EXISTS ix_prueba_control_resultado
  ON cumplimiento.prueba_control (resultado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_hallazgo_auditoria_codigo
  ON cumplimiento.hallazgo_auditoria (codigo);

CREATE INDEX IF NOT EXISTS ix_hallazgo_auditoria_origen
  ON cumplimiento.hallazgo_auditoria (origen);

CREATE INDEX IF NOT EXISTS ix_hallazgo_auditoria_severidad
  ON cumplimiento.hallazgo_auditoria (severidad);

CREATE INDEX IF NOT EXISTS ix_hallazgo_auditoria_plazo_regularizacion
  ON cumplimiento.hallazgo_auditoria (plazo_regularizacion);

CREATE INDEX IF NOT EXISTS ix_hallazgo_auditoria_estado
  ON cumplimiento.hallazgo_auditoria (estado);

CREATE INDEX IF NOT EXISTS ix_plan_accion_riesgo_fecha_compromiso
  ON cumplimiento.plan_accion_riesgo (fecha_compromiso);

CREATE INDEX IF NOT EXISTS ix_plan_accion_riesgo_estado
  ON cumplimiento.plan_accion_riesgo (estado);

CREATE INDEX IF NOT EXISTS ix_oficial_cumplimiento_usuario_id
  ON cumplimiento.oficial_cumplimiento (usuario_id);

CREATE INDEX IF NOT EXISTS ix_oficial_cumplimiento_activo
  ON cumplimiento.oficial_cumplimiento (activo);

CREATE INDEX IF NOT EXISTS ix_capacitacion_cumplimiento_usuario_id
  ON cumplimiento.capacitacion_cumplimiento (usuario_id);

CREATE INDEX IF NOT EXISTS ix_capacitacion_cumplimiento_fecha
  ON cumplimiento.capacitacion_cumplimiento (fecha);

CREATE INDEX IF NOT EXISTS ix_capacitacion_cumplimiento_periodo
  ON cumplimiento.capacitacion_cumplimiento (periodo);

CREATE INDEX IF NOT EXISTS ix_licencia_regulatoria_organismo
  ON catalogo.licencia_regulatoria (organismo);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'catalogo' AND c.relname = 'uq_licencia_regulatoria_numero_resolucion'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX catalogo.uq_licencia_regulatoria_numero_resolucion;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_licencia_regulatoria_numero_resolucion
  ON catalogo.licencia_regulatoria (numero_resolucion);

CREATE INDEX IF NOT EXISTS ix_licencia_regulatoria_estado
  ON catalogo.licencia_regulatoria (estado);

CREATE INDEX IF NOT EXISTS ix_entorno_prueba_regulado_licencia_regulatoria_id
  ON cumplimiento.entorno_prueba_regulado (licencia_regulatoria_id);

CREATE INDEX IF NOT EXISTS ix_entorno_prueba_regulado_estado
  ON cumplimiento.entorno_prueba_regulado (estado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_comite_gobierno_tipo
  ON cumplimiento.comite_gobierno (tipo);

CREATE INDEX IF NOT EXISTS ix_acta_comite_comite_gobierno_id
  ON cumplimiento.acta_comite (comite_gobierno_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_acta_comite_comite_gobierno_id_numero
  ON cumplimiento.acta_comite (comite_gobierno_id, numero);

CREATE INDEX IF NOT EXISTS ix_acta_comite_fecha
  ON cumplimiento.acta_comite (fecha);

CREATE UNIQUE INDEX IF NOT EXISTS uq_politica_interna_version_codigo
  ON cumplimiento.politica_interna (version, codigo);

CREATE INDEX IF NOT EXISTS ix_politica_interna_materia
  ON cumplimiento.politica_interna (materia);

CREATE INDEX IF NOT EXISTS ix_politica_interna_estado
  ON cumplimiento.politica_interna (estado);

CREATE INDEX IF NOT EXISTS ix_politica_interna_proxima_revision
  ON cumplimiento.politica_interna (proxima_revision);

CREATE INDEX IF NOT EXISTS ix_designacion_regulatoria_usuario_id
  ON cumplimiento.designacion_regulatoria (usuario_id);

CREATE INDEX IF NOT EXISTS ix_designacion_regulatoria_cargo
  ON cumplimiento.designacion_regulatoria (cargo);

CREATE INDEX IF NOT EXISTS ix_designacion_regulatoria_activo
  ON cumplimiento.designacion_regulatoria (activo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_activo_informacion_codigo
  ON cumplimiento.activo_informacion (codigo);

CREATE INDEX IF NOT EXISTS ix_activo_informacion_clasificacion
  ON cumplimiento.activo_informacion (clasificacion);

CREATE INDEX IF NOT EXISTS ix_activo_informacion_contiene_datos_personales
  ON cumplimiento.activo_informacion (contiene_datos_personales);

CREATE UNIQUE INDEX IF NOT EXISTS uq_incidente_seguridad_codigo
  ON cumplimiento.incidente_seguridad (codigo);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_activo_informacion_id
  ON cumplimiento.incidente_seguridad (activo_informacion_id);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_tipo
  ON cumplimiento.incidente_seguridad (tipo);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_severidad
  ON cumplimiento.incidente_seguridad (severidad);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_datos_personales_afectados
  ON cumplimiento.incidente_seguridad (datos_personales_afectados);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_detectado_en
  ON cumplimiento.incidente_seguridad (detectado_en);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_plazo_reporte
  ON cumplimiento.incidente_seguridad (plazo_reporte);

CREATE INDEX IF NOT EXISTS ix_incidente_seguridad_estado
  ON cumplimiento.incidente_seguridad (estado);

CREATE INDEX IF NOT EXISTS ix_lista_afectados_incidente_incidente_seguridad_id
  ON cumplimiento.lista_afectados_incidente (incidente_seguridad_id);

CREATE INDEX IF NOT EXISTS ix_titular_afectado_lista_afectados_incidente_id
  ON cumplimiento.titular_afectado (lista_afectados_incidente_id);

CREATE INDEX IF NOT EXISTS ix_titular_afectado_incidente_seguridad_id
  ON cumplimiento.titular_afectado (incidente_seguridad_id);

CREATE INDEX IF NOT EXISTS ix_titular_afectado_usuario_id
  ON cumplimiento.titular_afectado (usuario_id);

CREATE INDEX IF NOT EXISTS ix_estimacion_afectados_incidente_incidente_seguridad_id
  ON cumplimiento.estimacion_afectados_incidente (incidente_seguridad_id);

CREATE INDEX IF NOT EXISTS ix_cierre_aviso_incidente_incidente_seguridad_id
  ON cumplimiento.cierre_aviso_incidente (incidente_seguridad_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_plan_continuidad_proceso_critico
  ON cumplimiento.plan_continuidad (proceso_critico);

CREATE INDEX IF NOT EXISTS ix_plan_continuidad_proxima_prueba
  ON cumplimiento.plan_continuidad (proxima_prueba);

CREATE INDEX IF NOT EXISTS ix_prueba_continuidad_plan_continuidad_id
  ON cumplimiento.prueba_continuidad (plan_continuidad_id);

CREATE INDEX IF NOT EXISTS ix_prueba_continuidad_fecha
  ON cumplimiento.prueba_continuidad (fecha);

CREATE INDEX IF NOT EXISTS ix_prueba_continuidad_resultado
  ON cumplimiento.prueba_continuidad (resultado);

CREATE INDEX IF NOT EXISTS ix_contrato_tercero_es_critico
  ON cumplimiento.contrato_tercero (es_critico);

CREATE INDEX IF NOT EXISTS ix_contrato_tercero_accede_a_datos_personales
  ON cumplimiento.contrato_tercero (accede_a_datos_personales);

CREATE INDEX IF NOT EXISTS ix_contrato_tercero_estado
  ON cumplimiento.contrato_tercero (estado);

CREATE INDEX IF NOT EXISTS ix_evaluacion_tercero_contrato_tercero_id
  ON cumplimiento.evaluacion_tercero (contrato_tercero_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_evaluacion_tercero_contrato_tercero_id_periodo
  ON cumplimiento.evaluacion_tercero (contrato_tercero_id, periodo);

CREATE UNIQUE INDEX IF NOT EXISTS uq_regla_cumplimiento_codigo
  ON cumplimiento.regla_cumplimiento (codigo);

CREATE INDEX IF NOT EXISTS ix_alerta_cumplimiento_regla_id
  ON cumplimiento.alerta_cumplimiento (regla_id);

CREATE INDEX IF NOT EXISTS ix_alerta_cumplimiento_usuario_id
  ON cumplimiento.alerta_cumplimiento (usuario_id);

CREATE INDEX IF NOT EXISTS ix_alerta_cumplimiento_operacion_id
  ON cumplimiento.alerta_cumplimiento (operacion_id);

CREATE INDEX IF NOT EXISTS ix_alerta_cumplimiento_estado
  ON cumplimiento.alerta_cumplimiento (estado);

CREATE INDEX IF NOT EXISTS ix_alerta_cumplimiento_detectada_en
  ON cumplimiento.alerta_cumplimiento (detectada_en);

CREATE INDEX IF NOT EXISTS ix_reporte_operacion_sospechosa_usuario_id
  ON cumplimiento.reporte_operacion_sospechosa (usuario_id);

DO $nnd$ BEGIN
  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid
              JOIN pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = 'cumplimiento' AND c.relname = 'uq_reporte_operacion_sospechosa_numero_radicado'
               AND i.indnullsnotdistinct) THEN
    DROP INDEX cumplimiento.uq_reporte_operacion_sospechosa_numero_radicado;
  END IF;
END $nnd$;
CREATE UNIQUE INDEX IF NOT EXISTS uq_reporte_operacion_sospechosa_numero_radicado
  ON cumplimiento.reporte_operacion_sospechosa (numero_radicado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_lista_restrictiva_externa_version_nombre_lista
  ON cumplimiento.lista_restrictiva_externa (version, nombre_lista);

CREATE INDEX IF NOT EXISTS ix_coincidencia_lista_lista_id
  ON cumplimiento.coincidencia_lista (lista_id);

CREATE INDEX IF NOT EXISTS ix_coincidencia_lista_usuario_id
  ON cumplimiento.coincidencia_lista (usuario_id);

CREATE INDEX IF NOT EXISTS ix_coincidencia_lista_estado
  ON cumplimiento.coincidencia_lista (estado);

CREATE INDEX IF NOT EXISTS ix_cribado_contraparte_referencia_id
  ON cumplimiento.cribado_contraparte (referencia_id);

CREATE INDEX IF NOT EXISTS ix_cribado_contraparte_usuario_id
  ON cumplimiento.cribado_contraparte (usuario_id);

CREATE INDEX IF NOT EXISTS ix_cribado_contraparte_resultado
  ON cumplimiento.cribado_contraparte (resultado);

CREATE UNIQUE INDEX IF NOT EXISTS uq_cribado_contraparte_clave_idempotencia
  ON cumplimiento.cribado_contraparte (clave_idempotencia);

CREATE INDEX IF NOT EXISTS ix_persona_por_cribar_usuario_id
  ON cumplimiento.persona_por_cribar (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_persona_por_cribar_verificacion_id
  ON cumplimiento.persona_por_cribar (verificacion_id);

CREATE INDEX IF NOT EXISTS ix_persona_por_cribar_cribada_en
  ON cumplimiento.persona_por_cribar (cribada_en);

CREATE INDEX IF NOT EXISTS ix_freno_de_salidas_usuario_id
  ON cumplimiento.freno_de_salidas (usuario_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_freno_de_salidas_origen_id
  ON cumplimiento.freno_de_salidas (origen_id);

CREATE INDEX IF NOT EXISTS ix_freno_de_salidas_liberado_en
  ON cumplimiento.freno_de_salidas (liberado_en);

CREATE UNIQUE INDEX IF NOT EXISTS uq_recorrido_de_lista_versiones_listas
  ON cumplimiento.recorrido_de_lista (versiones_listas);
