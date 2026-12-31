-- R-AUD-01 · tablas append-only: sin UPDATE ni DELETE.
-- Generado por scripts/generar_ddl.py desde la lista APPEND_ONLY del modelo:
-- agregar una tabla a esa lista alcanza para que quede sellada.

CREATE OR REPLACE FUNCTION fn_aud_bloquear_mutacion() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'R-AUD-01: % es append-only; corrija con el movimiento inverso',
        TG_TABLE_NAME;
END $$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS tg_abono_recuperacion_append_only ON garantia.abono_recuperacion;
CREATE TRIGGER tg_abono_recuperacion_append_only
  BEFORE UPDATE OR DELETE ON garantia.abono_recuperacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_acceso_de_persona_append_only ON garantia.acceso_de_persona;
CREATE TRIGGER tg_acceso_de_persona_append_only
  BEFORE UPDATE OR DELETE ON garantia.acceso_de_persona
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_acceso_para_recargo_append_only ON aportes.acceso_para_recargo;
CREATE TRIGGER tg_acceso_para_recargo_append_only
  BEFORE UPDATE OR DELETE ON aportes.acceso_para_recargo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_aceptacion_contrato_append_only ON cumplimiento.aceptacion_contrato;
CREATE TRIGGER tg_aceptacion_contrato_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.aceptacion_contrato
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_acta_comite_append_only ON cumplimiento.acta_comite;
CREATE TRIGGER tg_acta_comite_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.acta_comite
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_actuacion_expediente_kyb_append_only ON publicidad.actuacion_expediente_kyb;
CREATE TRIGGER tg_actuacion_expediente_kyb_append_only
  BEFORE UPDATE OR DELETE ON publicidad.actuacion_expediente_kyb
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_alta_grupo_append_only ON grupos.alta_grupo;
CREATE TRIGGER tg_alta_grupo_append_only
  BEFORE UPDATE OR DELETE ON grupos.alta_grupo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_anulacion_de_documento_append_only ON erp.anulacion_de_documento;
CREATE TRIGGER tg_anulacion_de_documento_append_only
  BEFORE UPDATE OR DELETE ON erp.anulacion_de_documento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_aprobacion_factura_proveedor_append_only ON erp.aprobacion_factura_proveedor;
CREATE TRIGGER tg_aprobacion_factura_proveedor_append_only
  BEFORE UPDATE OR DELETE ON erp.aprobacion_factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_archivo_de_factura_append_only ON erp.archivo_de_factura;
CREATE TRIGGER tg_archivo_de_factura_append_only
  BEFORE UPDATE OR DELETE ON erp.archivo_de_factura
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_asiento_contable_append_only ON nucleo_financiero.asiento_contable;
CREATE TRIGGER tg_asiento_contable_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.asiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_aviso_emitido_append_only ON auditoria.aviso_emitido;
CREATE TRIGGER tg_aviso_emitido_append_only
  BEFORE UPDATE OR DELETE ON auditoria.aviso_emitido
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_bitacora_evento_append_only ON comun.bitacora_evento;
CREATE TRIGGER tg_bitacora_evento_append_only
  BEFORE UPDATE OR DELETE ON comun.bitacora_evento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_calificacion_turno_append_only ON grupos.calificacion_turno;
CREATE TRIGGER tg_calificacion_turno_append_only
  BEFORE UPDATE OR DELETE ON grupos.calificacion_turno
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_cierre_periodo_contable_append_only ON erp.cierre_periodo_contable;
CREATE TRIGGER tg_cierre_periodo_contable_append_only
  BEFORE UPDATE OR DELETE ON erp.cierre_periodo_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_clave_cerrada_append_only ON nucleo_financiero.clave_cerrada;
CREATE TRIGGER tg_clave_cerrada_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.clave_cerrada
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_clave_de_pago_cerrada_append_only ON aportes.clave_de_pago_cerrada;
CREATE TRIGGER tg_clave_de_pago_cerrada_append_only
  BEFORE UPDATE OR DELETE ON aportes.clave_de_pago_cerrada
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_clic_anuncio_append_only ON publicidad.clic_anuncio;
CREATE TRIGGER tg_clic_anuncio_append_only
  BEFORE UPDATE OR DELETE ON publicidad.clic_anuncio
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_cobro_cuenta_por_cobrar_append_only ON erp.cobro_cuenta_por_cobrar;
CREATE TRIGGER tg_cobro_cuenta_por_cobrar_append_only
  BEFORE UPDATE OR DELETE ON erp.cobro_cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_comision_exito_append_only ON inversiones.comision_exito;
CREATE TRIGGER tg_comision_exito_append_only
  BEFORE UPDATE OR DELETE ON inversiones.comision_exito
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_componente_score_append_only ON transparencia.componente_score;
CREATE TRIGGER tg_componente_score_append_only
  BEFORE UPDATE OR DELETE ON transparencia.componente_score
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_comprobante_inversion_append_only ON inversiones.comprobante_inversion;
CREATE TRIGGER tg_comprobante_inversion_append_only
  BEFORE UPDATE OR DELETE ON inversiones.comprobante_inversion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_conciliacion_interes_append_only ON inversiones.conciliacion_interes;
CREATE TRIGGER tg_conciliacion_interes_append_only
  BEFORE UPDATE OR DELETE ON inversiones.conciliacion_interes
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_consentimiento_inversion_append_only ON inversiones.consentimiento_inversion;
CREATE TRIGGER tg_consentimiento_inversion_append_only
  BEFORE UPDATE OR DELETE ON inversiones.consentimiento_inversion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_constancia_aviso_expediente_append_only ON garantia.constancia_aviso_expediente;
CREATE TRIGGER tg_constancia_aviso_expediente_append_only
  BEFORE UPDATE OR DELETE ON garantia.constancia_aviso_expediente
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_contrato_con_proveedor_append_only ON erp.contrato_con_proveedor;
CREATE TRIGGER tg_contrato_con_proveedor_append_only
  BEFORE UPDATE OR DELETE ON erp.contrato_con_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_control_contable_append_only ON nucleo_financiero.control_contable;
CREATE TRIGGER tg_control_contable_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.control_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_control_saldo_contable_append_only ON nucleo_financiero.control_saldo_contable;
CREATE TRIGGER tg_control_saldo_contable_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.control_saldo_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_conversion_anuncio_append_only ON publicidad.conversion_anuncio;
CREATE TRIGGER tg_conversion_anuncio_append_only
  BEFORE UPDATE OR DELETE ON publicidad.conversion_anuncio
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_correccion_de_publicidad_append_only ON erp.correccion_de_publicidad;
CREATE TRIGGER tg_correccion_de_publicidad_append_only
  BEFORE UPDATE OR DELETE ON erp.correccion_de_publicidad
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_corrida_pago_automatico_append_only ON aportes.corrida_pago_automatico;
CREATE TRIGGER tg_corrida_pago_automatico_append_only
  BEFORE UPDATE OR DELETE ON aportes.corrida_pago_automatico
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_cuenta_de_proveedor_append_only ON erp.cuenta_de_proveedor;
CREATE TRIGGER tg_cuenta_de_proveedor_append_only
  BEFORE UPDATE OR DELETE ON erp.cuenta_de_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_cuenta_por_cobrar_append_only ON erp.cuenta_por_cobrar;
CREATE TRIGGER tg_cuenta_por_cobrar_append_only
  BEFORE UPDATE OR DELETE ON erp.cuenta_por_cobrar
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_decision_de_anulacion_append_only ON garantia.decision_de_anulacion;
CREATE TRIGGER tg_decision_de_anulacion_append_only
  BEFORE UPDATE OR DELETE ON garantia.decision_de_anulacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_decision_ingreso_append_only ON grupos.decision_ingreso;
CREATE TRIGGER tg_decision_ingreso_append_only
  BEFORE UPDATE OR DELETE ON grupos.decision_ingreso
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_declaracion_sin_vinculo_append_only ON publicidad.declaracion_sin_vinculo;
CREATE TRIGGER tg_declaracion_sin_vinculo_append_only
  BEFORE UPDATE OR DELETE ON publicidad.declaracion_sin_vinculo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_depreciacion_activo_append_only ON erp.depreciacion_activo;
CREATE TRIGGER tg_depreciacion_activo_append_only
  BEFORE UPDATE OR DELETE ON erp.depreciacion_activo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_despliegue_registrado_append_only ON auditoria.despliegue_registrado;
CREATE TRIGGER tg_despliegue_registrado_append_only
  BEFORE UPDATE OR DELETE ON auditoria.despliegue_registrado
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_devengo_comision_append_only ON tarifas.devengo_comision;
CREATE TRIGGER tg_devengo_comision_append_only
  BEFORE UPDATE OR DELETE ON tarifas.devengo_comision
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_devengo_dpf_append_only ON inversiones.devengo_dpf;
CREATE TRIGGER tg_devengo_dpf_append_only
  BEFORE UPDATE OR DELETE ON inversiones.devengo_dpf
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_devolucion_de_movimiento_append_only ON nucleo_financiero.devolucion_de_movimiento;
CREATE TRIGGER tg_devolucion_de_movimiento_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.devolucion_de_movimiento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_devolucion_sin_saldo_append_only ON garantia.devolucion_sin_saldo;
CREATE TRIGGER tg_devolucion_sin_saldo_append_only
  BEFORE UPDATE OR DELETE ON garantia.devolucion_sin_saldo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_discrepancia_proveedor_append_only ON nucleo_financiero.discrepancia_proveedor;
CREATE TRIGGER tg_discrepancia_proveedor_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.discrepancia_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_distribucion_interes_append_only ON inversiones.distribucion_interes;
CREATE TRIGGER tg_distribucion_interes_append_only
  BEFORE UPDATE OR DELETE ON inversiones.distribucion_interes
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_ejecucion_presupuestaria_append_only ON erp.ejecucion_presupuestaria;
CREATE TRIGGER tg_ejecucion_presupuestaria_append_only
  BEFORE UPDATE OR DELETE ON erp.ejecucion_presupuestaria
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_encuesta_ticket_append_only ON conversaciones.encuesta_ticket;
CREATE TRIGGER tg_encuesta_ticket_append_only
  BEFORE UPDATE OR DELETE ON conversaciones.encuesta_ticket
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_enlace_asiento_documento_append_only ON erp.enlace_asiento_documento;
CREATE TRIGGER tg_enlace_asiento_documento_append_only
  BEFORE UPDATE OR DELETE ON erp.enlace_asiento_documento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_envio_regulatorio_append_only ON cumplimiento.envio_regulatorio;
CREATE TRIGGER tg_envio_regulatorio_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.envio_regulatorio
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_estado_cuenta_billetera_append_only ON nucleo_financiero.estado_cuenta_billetera;
CREATE TRIGGER tg_estado_cuenta_billetera_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.estado_cuenta_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_estado_financiero_generado_append_only ON erp.estado_financiero_generado;
CREATE TRIGGER tg_estado_financiero_generado_append_only
  BEFORE UPDATE OR DELETE ON erp.estado_financiero_generado
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evento_conversacion_append_only ON conversaciones.evento_conversacion;
CREATE TRIGGER tg_evento_conversacion_append_only
  BEFORE UPDATE OR DELETE ON conversaciones.evento_conversacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evento_reputacion_append_only ON transparencia.evento_reputacion;
CREATE TRIGGER tg_evento_reputacion_append_only
  BEFORE UPDATE OR DELETE ON transparencia.evento_reputacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evento_riesgo_operativo_append_only ON cumplimiento.evento_riesgo_operativo;
CREATE TRIGGER tg_evento_riesgo_operativo_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.evento_riesgo_operativo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evento_ticket_append_only ON conversaciones.evento_ticket;
CREATE TRIGGER tg_evento_ticket_append_only
  BEFORE UPDATE OR DELETE ON conversaciones.evento_ticket
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evidencia_medida_cuenta_append_only ON identidad.evidencia_medida_cuenta;
CREATE TRIGGER tg_evidencia_medida_cuenta_append_only
  BEFORE UPDATE OR DELETE ON identidad.evidencia_medida_cuenta
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evidencia_mfa_consumida_append_only ON nucleo_financiero.evidencia_mfa_consumida;
CREATE TRIGGER tg_evidencia_mfa_consumida_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.evidencia_mfa_consumida
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evidencia_step_up_consumida_append_only ON identidad.evidencia_step_up_consumida;
CREATE TRIGGER tg_evidencia_step_up_consumida_append_only
  BEFORE UPDATE OR DELETE ON identidad.evidencia_step_up_consumida
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evidencia_step_up_entrega_append_only ON entregas.evidencia_step_up_entrega;
CREATE TRIGGER tg_evidencia_step_up_entrega_append_only
  BEFORE UPDATE OR DELETE ON entregas.evidencia_step_up_entrega
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_evidencia_step_up_mensajeria_append_only ON notificaciones.evidencia_step_up_mensajeria;
CREATE TRIGGER tg_evidencia_step_up_mensajeria_append_only
  BEFORE UPDATE OR DELETE ON notificaciones.evidencia_step_up_mensajeria
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_extracto_de_empresa_append_only ON erp.extracto_de_empresa;
CREATE TRIGGER tg_extracto_de_empresa_append_only
  BEFORE UPDATE OR DELETE ON erp.extracto_de_empresa
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_factura_proveedor_append_only ON erp.factura_proveedor;
CREATE TRIGGER tg_factura_proveedor_append_only
  BEFORE UPDATE OR DELETE ON erp.factura_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_factura_publicidad_append_only ON publicidad.factura_publicidad;
CREATE TRIGGER tg_factura_publicidad_append_only
  BEFORE UPDATE OR DELETE ON publicidad.factura_publicidad
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_formulario_medido_de_nuevo_uif_append_only ON cumplimiento.formulario_medido_de_nuevo_uif;
CREATE TRIGGER tg_formulario_medido_de_nuevo_uif_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.formulario_medido_de_nuevo_uif
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_foto_expediente_append_only ON kyc.foto_expediente;
CREATE TRIGGER tg_foto_expediente_append_only
  BEFORE UPDATE OR DELETE ON kyc.foto_expediente
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_freno_acuerdo_append_only ON grupos.freno_acuerdo;
CREATE TRIGGER tg_freno_acuerdo_append_only
  BEFORE UPDATE OR DELETE ON grupos.freno_acuerdo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_gasto_de_rendicion_append_only ON erp.gasto_de_rendicion;
CREATE TRIGGER tg_gasto_de_rendicion_append_only
  BEFORE UPDATE OR DELETE ON erp.gasto_de_rendicion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_hecho_contable_recibido_append_only ON nucleo_financiero.hecho_contable_recibido;
CREATE TRIGGER tg_hecho_contable_recibido_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.hecho_contable_recibido
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_hecho_del_aviso_de_medida_append_only ON identidad.hecho_del_aviso_de_medida;
CREATE TRIGGER tg_hecho_del_aviso_de_medida_append_only
  BEFORE UPDATE OR DELETE ON identidad.hecho_del_aviso_de_medida
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_enlace_append_only ON publicidad.historial_enlace;
CREATE TRIGGER tg_historial_enlace_append_only
  BEFORE UPDATE OR DELETE ON publicidad.historial_enlace
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_estado_entrega_append_only ON entregas.historial_estado_entrega;
CREATE TRIGGER tg_historial_estado_entrega_append_only
  BEFORE UPDATE OR DELETE ON entregas.historial_estado_entrega
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_estado_incumplimiento_append_only ON garantia.historial_estado_incumplimiento;
CREATE TRIGGER tg_historial_estado_incumplimiento_append_only
  BEFORE UPDATE OR DELETE ON garantia.historial_estado_incumplimiento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_estado_medida_cuenta_append_only ON identidad.historial_estado_medida_cuenta;
CREATE TRIGGER tg_historial_estado_medida_cuenta_append_only
  BEFORE UPDATE OR DELETE ON identidad.historial_estado_medida_cuenta
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_estado_pago_append_only ON aportes.historial_estado_pago;
CREATE TRIGGER tg_historial_estado_pago_append_only
  BEFORE UPDATE OR DELETE ON aportes.historial_estado_pago
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_estado_reembolso_append_only ON aportes.historial_estado_reembolso;
CREATE TRIGGER tg_historial_estado_reembolso_append_only
  BEFORE UPDATE OR DELETE ON aportes.historial_estado_reembolso
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_historial_estado_webhook_append_only ON aportes.historial_estado_webhook;
CREATE TRIGGER tg_historial_estado_webhook_append_only
  BEFORE UPDATE OR DELETE ON aportes.historial_estado_webhook
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_impresion_anuncio_append_only ON publicidad.impresion_anuncio;
CREATE TRIGGER tg_impresion_anuncio_append_only
  BEFORE UPDATE OR DELETE ON publicidad.impresion_anuncio
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_indicador_kpi_append_only ON auditoria.indicador_kpi;
CREATE TRIGGER tg_indicador_kpi_append_only
  BEFORE UPDATE OR DELETE ON auditoria.indicador_kpi
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_indicador_publicado_append_only ON auditoria.indicador_publicado;
CREATE TRIGGER tg_indicador_publicado_append_only
  BEFORE UPDATE OR DELETE ON auditoria.indicador_publicado
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_intento_validacion_token_append_only ON identidad.intento_validacion_token;
CREATE TRIGGER tg_intento_validacion_token_append_only
  BEFORE UPDATE OR DELETE ON identidad.intento_validacion_token
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_linea_de_extracto_de_empresa_append_only ON erp.linea_de_extracto_de_empresa;
CREATE TRIGGER tg_linea_de_extracto_de_empresa_append_only
  BEFORE UPDATE OR DELETE ON erp.linea_de_extracto_de_empresa
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_linea_factura_publicidad_append_only ON publicidad.linea_factura_publicidad;
CREATE TRIGGER tg_linea_factura_publicidad_append_only
  BEFORE UPDATE OR DELETE ON publicidad.linea_factura_publicidad
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_logro_de_grupo_append_only ON transparencia.logro_de_grupo;
CREATE TRIGGER tg_logro_de_grupo_append_only
  BEFORE UPDATE OR DELETE ON transparencia.logro_de_grupo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_medicion_corregida_uif_append_only ON cumplimiento.medicion_corregida_uif;
CREATE TRIGGER tg_medicion_corregida_uif_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.medicion_corregida_uif
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_mensaje_ticket_append_only ON conversaciones.mensaje_ticket;
CREATE TRIGGER tg_mensaje_ticket_append_only
  BEFORE UPDATE OR DELETE ON conversaciones.mensaje_ticket
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_movimiento_billetera_append_only ON nucleo_financiero.movimiento_billetera;
CREATE TRIGGER tg_movimiento_billetera_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.movimiento_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_movimiento_contable_append_only ON nucleo_financiero.movimiento_contable;
CREATE TRIGGER tg_movimiento_contable_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.movimiento_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_movimiento_custodia_append_only ON nucleo_financiero.movimiento_custodia;
CREATE TRIGGER tg_movimiento_custodia_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.movimiento_custodia
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_movimiento_fondo_append_only ON garantia.movimiento_fondo;
CREATE TRIGGER tg_movimiento_fondo_append_only
  BEFORE UPDATE OR DELETE ON garantia.movimiento_fondo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_nota_de_credito_append_only ON erp.nota_de_credito;
CREATE TRIGGER tg_nota_de_credito_append_only
  BEFORE UPDATE OR DELETE ON erp.nota_de_credito
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_nota_ticket_append_only ON conversaciones.nota_ticket;
CREATE TRIGGER tg_nota_ticket_append_only
  BEFORE UPDATE OR DELETE ON conversaciones.nota_ticket
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_pago_append_only ON aportes.pago;
CREATE TRIGGER tg_pago_append_only
  BEFORE UPDATE OR DELETE ON aportes.pago
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_pago_a_proveedor_append_only ON erp.pago_a_proveedor;
CREATE TRIGGER tg_pago_a_proveedor_append_only
  BEFORE UPDATE OR DELETE ON erp.pago_a_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_parametro_congelado_grupo_append_only ON tarifas.parametro_congelado_grupo;
CREATE TRIGGER tg_parametro_congelado_grupo_append_only
  BEFORE UPDATE OR DELETE ON tarifas.parametro_congelado_grupo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_paso_caso_contable_append_only ON nucleo_financiero.paso_caso_contable;
CREATE TRIGGER tg_paso_caso_contable_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.paso_caso_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_paso_de_partida_append_only ON garantia.paso_de_partida;
CREATE TRIGGER tg_paso_de_partida_append_only
  BEFORE UPDATE OR DELETE ON garantia.paso_de_partida
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_pedido_refondeo_append_only ON entregas.pedido_refondeo;
CREATE TRIGGER tg_pedido_refondeo_append_only
  BEFORE UPDATE OR DELETE ON entregas.pedido_refondeo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_politica_marketing_append_only ON notificaciones.politica_marketing;
CREATE TRIGGER tg_politica_marketing_append_only
  BEFORE UPDATE OR DELETE ON notificaciones.politica_marketing
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_propuesta_de_anulacion_append_only ON garantia.propuesta_de_anulacion;
CREATE TRIGGER tg_propuesta_de_anulacion_append_only
  BEFORE UPDATE OR DELETE ON garantia.propuesta_de_anulacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_reconfirmacion_de_autor_append_only ON erp.reconfirmacion_de_autor;
CREATE TRIGGER tg_reconfirmacion_de_autor_append_only
  BEFORE UPDATE OR DELETE ON erp.reconfirmacion_de_autor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_reembolso_append_only ON aportes.reembolso;
CREATE TRIGGER tg_reembolso_append_only
  BEFORE UPDATE OR DELETE ON aportes.reembolso
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_registro_acceso_datos_append_only ON comun.registro_acceso_datos;
CREATE TRIGGER tg_registro_acceso_datos_append_only
  BEFORE UPDATE OR DELETE ON comun.registro_acceso_datos
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_registro_en_reporte_append_only ON cumplimiento.registro_en_reporte;
CREATE TRIGGER tg_registro_en_reporte_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.registro_en_reporte
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_registro_incumplimiento_append_only ON garantia.registro_incumplimiento;
CREATE TRIGGER tg_registro_incumplimiento_append_only
  BEFORE UPDATE OR DELETE ON garantia.registro_incumplimiento
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_registro_operacion_relevante_append_only ON cumplimiento.registro_operacion_relevante;
CREATE TRIGGER tg_registro_operacion_relevante_append_only
  BEFORE UPDATE OR DELETE ON cumplimiento.registro_operacion_relevante
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_registro_sellado_append_only ON transparencia.registro_sellado;
CREATE TRIGGER tg_registro_sellado_append_only
  BEFORE UPDATE OR DELETE ON transparencia.registro_sellado
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_rendicion_de_gastos_append_only ON erp.rendicion_de_gastos;
CREATE TRIGGER tg_rendicion_de_gastos_append_only
  BEFORE UPDATE OR DELETE ON erp.rendicion_de_gastos
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_representante_legal_anterior_append_only ON publicidad.representante_legal_anterior;
CREATE TRIGGER tg_representante_legal_anterior_append_only
  BEFORE UPDATE OR DELETE ON publicidad.representante_legal_anterior
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_resolucion_de_anulacion_append_only ON erp.resolucion_de_anulacion;
CREATE TRIGGER tg_resolucion_de_anulacion_append_only
  BEFORE UPDATE OR DELETE ON erp.resolucion_de_anulacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_resolucion_de_cuenta_de_proveedor_append_only ON erp.resolucion_de_cuenta_de_proveedor;
CREATE TRIGGER tg_resolucion_de_cuenta_de_proveedor_append_only
  BEFORE UPDATE OR DELETE ON erp.resolucion_de_cuenta_de_proveedor
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_resolucion_de_rendicion_append_only ON erp.resolucion_de_rendicion;
CREATE TRIGGER tg_resolucion_de_rendicion_append_only
  BEFORE UPDATE OR DELETE ON erp.resolucion_de_rendicion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_resolucion_de_tope_append_only ON erp.resolucion_de_tope;
CREATE TRIGGER tg_resolucion_de_tope_append_only
  BEFORE UPDATE OR DELETE ON erp.resolucion_de_tope
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_respaldo_registrado_append_only ON auditoria.respaldo_registrado;
CREATE TRIGGER tg_respaldo_registrado_append_only
  BEFORE UPDATE OR DELETE ON auditoria.respaldo_registrado
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_resultado_control_contable_append_only ON nucleo_financiero.resultado_control_contable;
CREATE TRIGGER tg_resultado_control_contable_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.resultado_control_contable
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_reverso_sin_recargo_append_only ON garantia.reverso_sin_recargo;
CREATE TRIGGER tg_reverso_sin_recargo_append_only
  BEFORE UPDATE OR DELETE ON garantia.reverso_sin_recargo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_revision_de_acceso_append_only ON identidad.revision_de_acceso;
CREATE TRIGGER tg_revision_de_acceso_append_only
  BEFORE UPDATE OR DELETE ON identidad.revision_de_acceso
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_saldo_diario_billetera_append_only ON nucleo_financiero.saldo_diario_billetera;
CREATE TRIGGER tg_saldo_diario_billetera_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.saldo_diario_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_segunda_aprobacion_factura_append_only ON erp.segunda_aprobacion_factura;
CREATE TRIGGER tg_segunda_aprobacion_factura_append_only
  BEFORE UPDATE OR DELETE ON erp.segunda_aprobacion_factura
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_snapshot_reputacion_append_only ON transparencia.snapshot_reputacion;
CREATE TRIGGER tg_snapshot_reputacion_append_only
  BEFORE UPDATE OR DELETE ON transparencia.snapshot_reputacion
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_snapshot_sorteo_append_only ON grupos.snapshot_sorteo;
CREATE TRIGGER tg_snapshot_sorteo_append_only
  BEFORE UPDATE OR DELETE ON grupos.snapshot_sorteo
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_sustitucion_administrador_append_only ON grupos.sustitucion_administrador;
CREATE TRIGGER tg_sustitucion_administrador_append_only
  BEFORE UPDATE OR DELETE ON grupos.sustitucion_administrador
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_tope_de_compra_append_only ON erp.tope_de_compra;
CREATE TRIGGER tg_tope_de_compra_append_only
  BEFORE UPDATE OR DELETE ON erp.tope_de_compra
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_transaccion_billetera_append_only ON nucleo_financiero.transaccion_billetera;
CREATE TRIGGER tg_transaccion_billetera_append_only
  BEFORE UPDATE OR DELETE ON nucleo_financiero.transaccion_billetera
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_valor_cuota_append_only ON inversiones.valor_cuota;
CREATE TRIGGER tg_valor_cuota_append_only
  BEFORE UPDATE OR DELETE ON inversiones.valor_cuota
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_verificacion_cuenta_destino_append_only ON entregas.verificacion_cuenta_destino;
CREATE TRIGGER tg_verificacion_cuenta_destino_append_only
  BEFORE UPDATE OR DELETE ON entregas.verificacion_cuenta_destino
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_version_condiciones_append_only ON inversiones.version_condiciones;
CREATE TRIGGER tg_version_condiciones_append_only
  BEFORE UPDATE OR DELETE ON inversiones.version_condiciones
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_version_respuesta_guardada_append_only ON conversaciones.version_respuesta_guardada;
CREATE TRIGGER tg_version_respuesta_guardada_append_only
  BEFORE UPDATE OR DELETE ON conversaciones.version_respuesta_guardada
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();

DROP TRIGGER IF EXISTS tg_webhook_pasarela_append_only ON aportes.webhook_pasarela;
CREATE TRIGGER tg_webhook_pasarela_append_only
  BEFORE UPDATE OR DELETE ON aportes.webhook_pasarela
  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();
