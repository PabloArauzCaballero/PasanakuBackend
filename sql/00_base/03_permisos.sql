-- Permisos sobre las tablas ya creadas (invariante 11).
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- Se aplica DESPUES de crear las tablas: ALTER DEFAULT PRIVILEGES solo
-- cubre lo que se cree a partir de entonces.

GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA aportes TO svc_aportes;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_aportes;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_aportes;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA aportes TO svc_aportes;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_aportes;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA auditoria TO svc_auditoria;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_auditoria;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_auditoria;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA auditoria TO svc_auditoria;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_auditoria;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA conversaciones TO svc_conversaciones;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_conversaciones;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_conversaciones;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA conversaciones TO svc_conversaciones;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_conversaciones;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA cumplimiento TO svc_cumplimiento;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_cumplimiento;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_cumplimiento;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA cumplimiento TO svc_cumplimiento;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_cumplimiento;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA entregas TO svc_entregas;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_entregas;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_entregas;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA entregas TO svc_entregas;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_entregas;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA erp TO svc_erp;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_erp;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_erp;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA erp TO svc_erp;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_erp;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA garantia TO svc_garantia;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_garantia;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_garantia;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA garantia TO svc_garantia;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_garantia;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA grupos TO svc_grupos;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_grupos;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_grupos;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA grupos TO svc_grupos;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_grupos;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA identidad TO svc_identidad;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_identidad;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_identidad;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA identidad TO svc_identidad;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_identidad;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA inversiones TO svc_inversiones;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_inversiones;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_inversiones;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA inversiones TO svc_inversiones;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_inversiones;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA kyc TO svc_kyc;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_kyc;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_kyc;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA kyc TO svc_kyc;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_kyc;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA notificaciones TO svc_notificaciones;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_notificaciones;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_notificaciones;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA notificaciones TO svc_notificaciones;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_notificaciones;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA nucleo_financiero TO svc_nucleo_financiero;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_nucleo_financiero;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_nucleo_financiero;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA nucleo_financiero TO svc_nucleo_financiero;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_nucleo_financiero;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA organizador TO svc_organizador;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_organizador;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_organizador;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA organizador TO svc_organizador;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_organizador;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA publicidad TO svc_publicidad;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_publicidad;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_publicidad;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA publicidad TO svc_publicidad;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_publicidad;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA tarifas TO svc_tarifas;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_tarifas;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_tarifas;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA tarifas TO svc_tarifas;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_tarifas;
GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA transparencia TO svc_transparencia;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO svc_transparencia;
GRANT INSERT ON ALL TABLES IN SCHEMA comun TO svc_transparencia;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA transparencia TO svc_transparencia;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA comun TO svc_transparencia;

-- Lectura de las bitacoras compartidas: ademas de rol_auditor, solo el servicio que existe para
-- consultarlas (modelo.py -> COMPARTIDAS_LECTURA). Los demas svc_* siguen sin leer el rastro ajeno.
GRANT SELECT ON comun.bitacora_evento TO svc_auditoria;

-- L13 · Lectura para los reportes de CU-58: SELECT por columna, enumerado en
--   modelo.py -> LECTURA_DE_REPORTES. El RLS de rol_aplicacion sigue rigiendo.
GRANT USAGE ON SCHEMA aportes TO svc_auditoria;
GRANT USAGE ON SCHEMA cumplimiento TO svc_auditoria;
GRANT USAGE ON SCHEMA garantia TO svc_auditoria;
GRANT USAGE ON SCHEMA grupos TO svc_auditoria;
GRANT USAGE ON SCHEMA identidad TO svc_auditoria;
GRANT USAGE ON SCHEMA nucleo_financiero TO svc_auditoria;
GRANT USAGE ON SCHEMA organizador TO svc_auditoria;
GRANT SELECT (pago_id, estado, diferencia_monto) ON aportes.conciliacion TO svc_auditoria;
GRANT SELECT (id, grupo_id, periodo_id, participante_id, estado, monto_esperado, saldo_pendiente, moneda, fecha_vencimiento, dias_mora) ON aportes.obligacion_aporte TO svc_auditoria;
GRANT SELECT (id, obligacion_id, fecha_hora_pago, monto, moneda, canal, estado, referencia_proveedor) ON aportes.pago TO svc_auditoria;
GRANT SELECT (registrada_en, formulario, concepto_operacion, monto_equivalente_usd, usuario_id, reporte_regulatorio_id) ON cumplimiento.registro_operacion_relevante TO svc_auditoria;
GRANT SELECT (id, grupo_id, moneda) ON garantia.fondo_garantia TO svc_auditoria;
GRANT SELECT (fondo_id, fecha, tipo, monto, saldo_resultante, descripcion) ON garantia.movimiento_fondo TO svc_auditoria;
GRANT SELECT (id, grupo_id, codigo_expediente, tipo, severidad, estado, monto_involucrado, monto_recuperado, detectado_en, notificado_en, cerrado_en) ON garantia.registro_incumplimiento TO svc_auditoria;
GRANT SELECT (grupo_id, creador_id) ON grupos.alta_grupo TO svc_auditoria;
GRANT SELECT (id, participante_id) ON grupos.cupo TO svc_auditoria;
GRANT SELECT (id, organizador_id, estado) ON grupos.grupo TO svc_auditoria;
GRANT SELECT (id, grupo_id, usuario_id) ON grupos.participante TO svc_auditoria;
GRANT SELECT (cupo_id, orden_asignado) ON grupos.turno TO svc_auditoria;
GRANT SELECT (id, codigo_publico) ON identidad.usuario TO svc_auditoria;
GRANT SELECT (id, usuario_id, moneda) ON nucleo_financiero.cuenta_billetera TO svc_auditoria;
GRANT SELECT (id, estado, moneda, saldo_segun_libro, saldo_segun_banco, fecha_saldo) ON nucleo_financiero.cuenta_custodia TO svc_auditoria;
GRANT SELECT (transaccion_id, cuenta_billetera_id, orden, sentido, monto, glosa, saldo_disponible_posterior, registrado_en) ON nucleo_financiero.movimiento_billetera TO svc_auditoria;
GRANT SELECT (id, tipo) ON nucleo_financiero.transaccion_billetera TO svc_auditoria;
GRANT SELECT (id, usuario_id, estado) ON organizador.organizador TO svc_auditoria;
-- CU-191 · los envios que no salieron, de cada outbox: estado e intentos, nunca el contenido.
GRANT USAGE ON SCHEMA aportes TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON aportes.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA conversaciones TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON conversaciones.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA cumplimiento TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON cumplimiento.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA entregas TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON entregas.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA erp TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON erp.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA garantia TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON garantia.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA grupos TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON grupos.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA identidad TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON identidad.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA inversiones TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON inversiones.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA kyc TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON kyc.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA notificaciones TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON notificaciones.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA nucleo_financiero TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON nucleo_financiero.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA organizador TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON organizador.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA publicidad TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON publicidad.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA tarifas TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON tarifas.evento_dominio TO svc_auditoria;
GRANT USAGE ON SCHEMA transparencia TO svc_auditoria;
GRANT SELECT (id, tipo, estado, intentos, ocurrido_en, proximo_intento_en, ultimo_error) ON transparencia.evento_dominio TO svc_auditoria;

-- E6 · Lectura del evaluador de alarmas: SELECT por columna, enumerado en
--   modelo.py -> LECTURA_DE_ALARMAS, y el estado del outbox de cada servicio. No escribe nada.
GRANT USAGE ON SCHEMA aportes TO rol_alarmas;
GRANT USAGE ON SCHEMA auditoria TO rol_alarmas;
GRANT USAGE ON SCHEMA conversaciones TO rol_alarmas;
GRANT USAGE ON SCHEMA cumplimiento TO rol_alarmas;
GRANT USAGE ON SCHEMA entregas TO rol_alarmas;
GRANT USAGE ON SCHEMA erp TO rol_alarmas;
GRANT USAGE ON SCHEMA garantia TO rol_alarmas;
GRANT USAGE ON SCHEMA grupos TO rol_alarmas;
GRANT USAGE ON SCHEMA identidad TO rol_alarmas;
GRANT USAGE ON SCHEMA inversiones TO rol_alarmas;
GRANT USAGE ON SCHEMA kyc TO rol_alarmas;
GRANT USAGE ON SCHEMA notificaciones TO rol_alarmas;
GRANT USAGE ON SCHEMA nucleo_financiero TO rol_alarmas;
GRANT USAGE ON SCHEMA organizador TO rol_alarmas;
GRANT USAGE ON SCHEMA publicidad TO rol_alarmas;
GRANT USAGE ON SCHEMA tarifas TO rol_alarmas;
GRANT USAGE ON SCHEMA transparencia TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON aportes.evento_dominio TO rol_alarmas;
GRANT SELECT (saldo_pendiente, estado, fecha_fin_gracia, grupo_id, moneda) ON aportes.obligacion_aporte TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON auditoria.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON conversaciones.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON cumplimiento.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON entregas.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON erp.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON garantia.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON grupos.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON identidad.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON inversiones.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON kyc.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON notificaciones.evento_dominio TO rol_alarmas;
GRANT SELECT (cuenta_custodia_id, fecha, ejecutada_en, saldo_custodia, saldo_dinero_electronico, diferencia) ON nucleo_financiero.conciliacion_custodia TO rol_alarmas;
GRANT SELECT (id, estado, tipo, moneda) ON nucleo_financiero.cuenta_custodia TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON nucleo_financiero.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON organizador.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON publicidad.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON tarifas.evento_dominio TO rol_alarmas;
GRANT SELECT (id, agregado_id, estado, ocurrido_en, tomado_en, intentos, proximo_intento_en) ON transparencia.evento_dominio TO rol_alarmas;

GRANT SELECT ON ALL TABLES IN SCHEMA aportes TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA auditoria TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA conversaciones TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA cumplimiento TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA entregas TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA erp TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA garantia TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA grupos TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA identidad TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA inversiones TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA kyc TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA notificaciones TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA nucleo_financiero TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA organizador TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA publicidad TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA tarifas TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA transparencia TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA catalogo TO rol_auditor;
GRANT SELECT ON ALL TABLES IN SCHEMA comun TO rol_auditor;

-- Append-only: ni el rol dueño puede editar. La base rechaza; el
-- analisis estatico solo adelanta el fallo (invariante 5).
REVOKE UPDATE, DELETE ON garantia.abono_recuperacion FROM svc_garantia;
REVOKE UPDATE, DELETE ON garantia.acceso_de_persona FROM svc_garantia;
REVOKE UPDATE, DELETE ON aportes.acceso_para_recargo FROM svc_aportes;
REVOKE UPDATE, DELETE ON cumplimiento.aceptacion_contrato FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON cumplimiento.acta_comite FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON publicidad.actuacion_expediente_kyb FROM svc_publicidad;
REVOKE UPDATE, DELETE ON grupos.alta_grupo FROM svc_grupos;
REVOKE UPDATE, DELETE ON erp.anulacion_de_documento FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.aprobacion_factura_proveedor FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.archivo_de_factura FROM svc_erp;
REVOKE UPDATE, DELETE ON nucleo_financiero.asiento_contable FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON auditoria.aviso_emitido FROM svc_auditoria;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_aportes;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_auditoria;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_entregas;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_erp;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_garantia;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_grupos;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_identidad;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_inversiones;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_kyc;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_notificaciones;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_organizador;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_publicidad;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_tarifas;
REVOKE UPDATE, DELETE ON comun.bitacora_evento FROM svc_transparencia;
REVOKE UPDATE, DELETE ON grupos.calificacion_turno FROM svc_grupos;
REVOKE UPDATE, DELETE ON erp.cierre_periodo_contable FROM svc_erp;
REVOKE UPDATE, DELETE ON nucleo_financiero.clave_cerrada FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON aportes.clave_de_pago_cerrada FROM svc_aportes;
REVOKE UPDATE, DELETE ON publicidad.clic_anuncio FROM svc_publicidad;
REVOKE UPDATE, DELETE ON erp.cobro_cuenta_por_cobrar FROM svc_erp;
REVOKE UPDATE, DELETE ON inversiones.comision_exito FROM svc_inversiones;
REVOKE UPDATE, DELETE ON transparencia.componente_score FROM svc_transparencia;
REVOKE UPDATE, DELETE ON inversiones.comprobante_inversion FROM svc_inversiones;
REVOKE UPDATE, DELETE ON inversiones.conciliacion_interes FROM svc_inversiones;
REVOKE UPDATE, DELETE ON inversiones.consentimiento_inversion FROM svc_inversiones;
REVOKE UPDATE, DELETE ON garantia.constancia_aviso_expediente FROM svc_garantia;
REVOKE UPDATE, DELETE ON erp.contrato_con_proveedor FROM svc_erp;
REVOKE UPDATE, DELETE ON nucleo_financiero.control_contable FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON nucleo_financiero.control_saldo_contable FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON publicidad.conversion_anuncio FROM svc_publicidad;
REVOKE UPDATE, DELETE ON erp.correccion_de_publicidad FROM svc_erp;
REVOKE UPDATE, DELETE ON aportes.corrida_pago_automatico FROM svc_aportes;
REVOKE UPDATE, DELETE ON erp.cuenta_de_proveedor FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.cuenta_por_cobrar FROM svc_erp;
REVOKE UPDATE, DELETE ON garantia.decision_de_anulacion FROM svc_garantia;
REVOKE UPDATE, DELETE ON grupos.decision_ingreso FROM svc_grupos;
REVOKE UPDATE, DELETE ON erp.depreciacion_activo FROM svc_erp;
REVOKE UPDATE, DELETE ON auditoria.despliegue_registrado FROM svc_auditoria;
REVOKE UPDATE, DELETE ON tarifas.devengo_comision FROM svc_tarifas;
REVOKE UPDATE, DELETE ON inversiones.devengo_dpf FROM svc_inversiones;
REVOKE UPDATE, DELETE ON nucleo_financiero.devolucion_de_movimiento FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON garantia.devolucion_sin_saldo FROM svc_garantia;
REVOKE UPDATE, DELETE ON nucleo_financiero.discrepancia_proveedor FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON inversiones.distribucion_interes FROM svc_inversiones;
REVOKE UPDATE, DELETE ON erp.ejecucion_presupuestaria FROM svc_erp;
REVOKE UPDATE, DELETE ON conversaciones.encuesta_ticket FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON erp.enlace_asiento_documento FROM svc_erp;
REVOKE UPDATE, DELETE ON cumplimiento.envio_regulatorio FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON nucleo_financiero.estado_cuenta_billetera FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON erp.estado_financiero_generado FROM svc_erp;
REVOKE UPDATE, DELETE ON conversaciones.evento_conversacion FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON transparencia.evento_reputacion FROM svc_transparencia;
REVOKE UPDATE, DELETE ON cumplimiento.evento_riesgo_operativo FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON conversaciones.evento_ticket FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON identidad.evidencia_medida_cuenta FROM svc_identidad;
REVOKE UPDATE, DELETE ON nucleo_financiero.evidencia_mfa_consumida FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON identidad.evidencia_step_up_consumida FROM svc_identidad;
REVOKE UPDATE, DELETE ON entregas.evidencia_step_up_entrega FROM svc_entregas;
REVOKE UPDATE, DELETE ON notificaciones.evidencia_step_up_mensajeria FROM svc_notificaciones;
REVOKE UPDATE, DELETE ON erp.extracto_de_empresa FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.factura_proveedor FROM svc_erp;
REVOKE UPDATE, DELETE ON publicidad.factura_publicidad FROM svc_publicidad;
REVOKE UPDATE, DELETE ON cumplimiento.formulario_medido_de_nuevo_uif FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON kyc.foto_expediente FROM svc_kyc;
REVOKE UPDATE, DELETE ON grupos.freno_acuerdo FROM svc_grupos;
REVOKE UPDATE, DELETE ON erp.gasto_de_rendicion FROM svc_erp;
REVOKE UPDATE, DELETE ON nucleo_financiero.hecho_contable_recibido FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON identidad.hecho_del_aviso_de_medida FROM svc_identidad;
REVOKE UPDATE, DELETE ON publicidad.historial_enlace FROM svc_publicidad;
REVOKE UPDATE, DELETE ON entregas.historial_estado_entrega FROM svc_entregas;
REVOKE UPDATE, DELETE ON garantia.historial_estado_incumplimiento FROM svc_garantia;
REVOKE UPDATE, DELETE ON identidad.historial_estado_medida_cuenta FROM svc_identidad;
REVOKE UPDATE, DELETE ON aportes.historial_estado_pago FROM svc_aportes;
REVOKE UPDATE, DELETE ON aportes.historial_estado_reembolso FROM svc_aportes;
REVOKE UPDATE, DELETE ON aportes.historial_estado_webhook FROM svc_aportes;
REVOKE UPDATE, DELETE ON publicidad.impresion_anuncio FROM svc_publicidad;
REVOKE UPDATE, DELETE ON auditoria.indicador_kpi FROM svc_auditoria;
REVOKE UPDATE, DELETE ON auditoria.indicador_publicado FROM svc_auditoria;
REVOKE UPDATE, DELETE ON identidad.intento_validacion_token FROM svc_identidad;
REVOKE UPDATE, DELETE ON erp.linea_de_extracto_de_empresa FROM svc_erp;
REVOKE UPDATE, DELETE ON publicidad.linea_factura_publicidad FROM svc_publicidad;
REVOKE UPDATE, DELETE ON transparencia.logro_de_grupo FROM svc_transparencia;
REVOKE UPDATE, DELETE ON cumplimiento.medicion_corregida_uif FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON conversaciones.mensaje_ticket FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON nucleo_financiero.movimiento_billetera FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON nucleo_financiero.movimiento_contable FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON nucleo_financiero.movimiento_custodia FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON garantia.movimiento_fondo FROM svc_garantia;
REVOKE UPDATE, DELETE ON erp.nota_de_credito FROM svc_erp;
REVOKE UPDATE, DELETE ON conversaciones.nota_ticket FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON aportes.pago FROM svc_aportes;
REVOKE UPDATE, DELETE ON erp.pago_a_proveedor FROM svc_erp;
REVOKE UPDATE, DELETE ON tarifas.parametro_congelado_grupo FROM svc_tarifas;
REVOKE UPDATE, DELETE ON nucleo_financiero.paso_caso_contable FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON entregas.pedido_refondeo FROM svc_entregas;
REVOKE UPDATE, DELETE ON notificaciones.politica_marketing FROM svc_notificaciones;
REVOKE UPDATE, DELETE ON garantia.propuesta_de_anulacion FROM svc_garantia;
REVOKE UPDATE, DELETE ON erp.reconfirmacion_de_autor FROM svc_erp;
REVOKE UPDATE, DELETE ON aportes.reembolso FROM svc_aportes;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_aportes;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_auditoria;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_entregas;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_erp;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_garantia;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_grupos;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_identidad;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_inversiones;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_kyc;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_notificaciones;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_organizador;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_publicidad;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_tarifas;
REVOKE UPDATE, DELETE ON comun.registro_acceso_datos FROM svc_transparencia;
REVOKE UPDATE, DELETE ON cumplimiento.registro_en_reporte FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON garantia.registro_incumplimiento FROM svc_garantia;
REVOKE UPDATE, DELETE ON cumplimiento.registro_operacion_relevante FROM svc_cumplimiento;
REVOKE UPDATE, DELETE ON transparencia.registro_sellado FROM svc_transparencia;
REVOKE UPDATE, DELETE ON erp.rendicion_de_gastos FROM svc_erp;
REVOKE UPDATE, DELETE ON publicidad.representante_legal_anterior FROM svc_publicidad;
REVOKE UPDATE, DELETE ON erp.resolucion_de_anulacion FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.resolucion_de_cuenta_de_proveedor FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.resolucion_de_rendicion FROM svc_erp;
REVOKE UPDATE, DELETE ON erp.resolucion_de_tope FROM svc_erp;
REVOKE UPDATE, DELETE ON auditoria.respaldo_registrado FROM svc_auditoria;
REVOKE UPDATE, DELETE ON nucleo_financiero.resultado_control_contable FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON garantia.reverso_sin_recargo FROM svc_garantia;
REVOKE UPDATE, DELETE ON nucleo_financiero.saldo_diario_billetera FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON erp.segunda_aprobacion_factura FROM svc_erp;
REVOKE UPDATE, DELETE ON transparencia.snapshot_reputacion FROM svc_transparencia;
REVOKE UPDATE, DELETE ON grupos.snapshot_sorteo FROM svc_grupos;
REVOKE UPDATE, DELETE ON grupos.sustitucion_administrador FROM svc_grupos;
REVOKE UPDATE, DELETE ON erp.tope_de_compra FROM svc_erp;
REVOKE UPDATE, DELETE ON nucleo_financiero.transaccion_billetera FROM svc_nucleo_financiero;
REVOKE UPDATE, DELETE ON inversiones.valor_cuota FROM svc_inversiones;
REVOKE UPDATE, DELETE ON entregas.verificacion_cuenta_destino FROM svc_entregas;
REVOKE UPDATE, DELETE ON inversiones.version_condiciones FROM svc_inversiones;
REVOKE UPDATE, DELETE ON conversaciones.version_respuesta_guardada FROM svc_conversaciones;
REVOKE UPDATE, DELETE ON aportes.webhook_pasarela FROM svc_aportes;

-- R-CTB-22 · ningun servicio escribe el plan de cuentas: el saldo lo suma el trigger, con el dueño. Queda UPDATE sobre
--   el nombre porque sin permiso sobre alguna columna no se puede bloquear la fila, y CU-24 la bloquea.
REVOKE INSERT, UPDATE ON nucleo_financiero.cuenta_contable FROM svc_nucleo_financiero;
GRANT UPDATE (nombre) ON nucleo_financiero.cuenta_contable TO svc_nucleo_financiero;
-- R-CTB-26 · los pasos de un caso los escribe la base (tg_caso_contable_paso); el servicio no puede inventar uno.
REVOKE INSERT ON nucleo_financiero.paso_caso_contable FROM svc_nucleo_financiero;

-- B-08 · DELETE tabla por tabla (BORRABLES en scripts/generar_ddl.py). Ninguna es append-only:
--   el generador lo verifica. RLS sigue mandando donde la tabla la tiene.
-- NO_BORRABLES: el DELETE se revoca de forma explícita (converge una base que lo tuvo).
REVOKE DELETE ON cumplimiento.beneficiario_final FROM svc_cumplimiento;  -- declaración de debida diligencia: R-AUD-08 (Ley 393, 10 años); se rediseña con vigencia
REVOKE DELETE ON cumplimiento.declaracion_pep FROM svc_cumplimiento;  -- declaración de debida diligencia: R-AUD-08
REVOKE DELETE ON identidad.factor_mfa FROM svc_identidad;  -- factor de autenticación: se desactiva, no se borra (el DELETE de CU-04 se quita por código)
REVOKE DELETE ON transparencia.puntaje_reputacion FROM svc_transparencia;  -- R-REP-02/CU-71: el recálculo cierra la vigencia; el anterior explica el orden de cobro
REVOKE DELETE ON identidad.rol_permiso FROM svc_identidad;  -- D3 (Pablo, 2026-12-08): revocar un permiso cierra su vigencia (`vigente_hasta`), nunca se borra la fila
-- TableroRepositorio.compartir/borrar (CU-241): cada cambio de areas queda en bitacora_evento.
GRANT DELETE ON auditoria.area_de_tablero TO svc_auditoria;
-- EnvioRepositorio.sacarDeLaCola/aColaMuerta (CU-83): cola técnica: el envío queda en envio_notificacion y el agotado en cola_muerta.
GRANT DELETE ON notificaciones.cola_envio TO svc_notificaciones;
-- ReaccionRepositorio.quitar (CU-154): quien reaccionó quita la suya; que la puso y la quitó queda en evento_conversacion.
GRANT DELETE ON conversaciones.reaccion_chat TO svc_conversaciones;
-- ErroresDeClienteRepositorio.olvidarSesiones (CU-189): detalle técnico con plazo de conservación; el total queda en grupo_error_cliente.
GRANT DELETE ON auditoria.sesion_error_cliente TO svc_auditoria;
-- TableroRepositorio.borrar (CU-240): preferencia de pantalla: sin valores ni permisos; lo compartido queda en bitacora_evento.
GRANT DELETE ON auditoria.tablero TO svc_auditoria;
-- TableroRepositorio.cambiar/borrar (CU-240): que indicadores muestra un tablero: se reemplazan enteros al guardarlo.
GRANT DELETE ON auditoria.tarjeta_de_tablero TO svc_auditoria;

-- ADR-095 · SOLO_LECTURA: el servicio los lee; los cambia la siembra.
REVOKE INSERT, UPDATE ON identidad.par_incompatible FROM svc_identidad;  -- ADR-095: el servicio no puede apagar la segregación de funciones que lo controla (R-SEG-21)
-- ADR-029 · catalogo: lo lee todo el mundo (SELECT ya otorgado), pero
--   la escritura en caliente la tiene solo el servicio dueño del ciclo
--   administrativo. El resto de svc_* no puede cambiar un parametro.
GRANT INSERT, UPDATE ON catalogo.impuesto TO svc_tarifas;
GRANT INSERT, UPDATE ON catalogo.licencia_regulatoria TO svc_cumplimiento;
GRANT INSERT, UPDATE ON catalogo.limite_operativo_billetera TO svc_cumplimiento;
GRANT INSERT, UPDATE ON catalogo.tarifario TO svc_tarifas;
GRANT INSERT, UPDATE ON catalogo.tipo_cambio TO svc_tarifas;
GRANT INSERT, UPDATE ON catalogo.umbral_operativo TO svc_cumplimiento;
GRANT INSERT, UPDATE ON catalogo.umbral_reporte_uif TO svc_cumplimiento;

-- ADR-027 · outbox por esquema: el svc_* dueño publica su propio
--   outbox, pero el payload es inmutable. UPDATE SOLO sobre las
--   columnas de estado; evento_consumido no se edita nunca.
REVOKE UPDATE ON aportes.evento_dominio FROM svc_aportes;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON aportes.evento_dominio TO svc_aportes;
REVOKE UPDATE ON aportes.evento_consumido FROM svc_aportes;
REVOKE UPDATE ON aportes.evento_apartado FROM svc_aportes;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON aportes.evento_apartado TO svc_aportes;
REVOKE UPDATE ON aportes.corrida_de_atrasados FROM svc_aportes;
GRANT UPDATE (publicados, ultimo_ocurrido_en, ultimo_evento, terminada_en) ON aportes.corrida_de_atrasados TO svc_aportes;
REVOKE UPDATE ON auditoria.evento_dominio FROM svc_auditoria;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON auditoria.evento_dominio TO svc_auditoria;
REVOKE UPDATE ON auditoria.evento_consumido FROM svc_auditoria;
REVOKE UPDATE ON auditoria.evento_apartado FROM svc_auditoria;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON auditoria.evento_apartado TO svc_auditoria;
REVOKE UPDATE ON conversaciones.evento_dominio FROM svc_conversaciones;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON conversaciones.evento_dominio TO svc_conversaciones;
REVOKE UPDATE ON conversaciones.evento_consumido FROM svc_conversaciones;
REVOKE UPDATE ON conversaciones.evento_apartado FROM svc_conversaciones;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON conversaciones.evento_apartado TO svc_conversaciones;
REVOKE UPDATE ON cumplimiento.evento_dominio FROM svc_cumplimiento;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON cumplimiento.evento_dominio TO svc_cumplimiento;
REVOKE UPDATE ON cumplimiento.evento_consumido FROM svc_cumplimiento;
REVOKE UPDATE ON cumplimiento.evento_apartado FROM svc_cumplimiento;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON cumplimiento.evento_apartado TO svc_cumplimiento;
REVOKE UPDATE ON entregas.evento_dominio FROM svc_entregas;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON entregas.evento_dominio TO svc_entregas;
REVOKE UPDATE ON entregas.evento_consumido FROM svc_entregas;
REVOKE UPDATE ON entregas.evento_apartado FROM svc_entregas;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON entregas.evento_apartado TO svc_entregas;
REVOKE UPDATE ON entregas.corrida_de_atrasados FROM svc_entregas;
GRANT UPDATE (publicados, ultimo_ocurrido_en, ultimo_evento, terminada_en) ON entregas.corrida_de_atrasados TO svc_entregas;
REVOKE UPDATE ON erp.evento_dominio FROM svc_erp;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON erp.evento_dominio TO svc_erp;
REVOKE UPDATE ON erp.evento_consumido FROM svc_erp;
REVOKE UPDATE ON erp.evento_apartado FROM svc_erp;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON erp.evento_apartado TO svc_erp;
REVOKE UPDATE ON garantia.evento_dominio FROM svc_garantia;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON garantia.evento_dominio TO svc_garantia;
REVOKE UPDATE ON garantia.evento_consumido FROM svc_garantia;
REVOKE UPDATE ON garantia.evento_apartado FROM svc_garantia;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON garantia.evento_apartado TO svc_garantia;
REVOKE UPDATE ON garantia.corrida_de_atrasados FROM svc_garantia;
GRANT UPDATE (publicados, ultimo_ocurrido_en, ultimo_evento, terminada_en) ON garantia.corrida_de_atrasados TO svc_garantia;
REVOKE UPDATE ON grupos.evento_dominio FROM svc_grupos;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON grupos.evento_dominio TO svc_grupos;
REVOKE UPDATE ON grupos.evento_consumido FROM svc_grupos;
REVOKE UPDATE ON grupos.evento_apartado FROM svc_grupos;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON grupos.evento_apartado TO svc_grupos;
REVOKE UPDATE ON identidad.evento_dominio FROM svc_identidad;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON identidad.evento_dominio TO svc_identidad;
REVOKE UPDATE ON identidad.evento_consumido FROM svc_identidad;
REVOKE UPDATE ON identidad.evento_apartado FROM svc_identidad;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON identidad.evento_apartado TO svc_identidad;
REVOKE UPDATE ON inversiones.evento_dominio FROM svc_inversiones;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON inversiones.evento_dominio TO svc_inversiones;
REVOKE UPDATE ON inversiones.evento_consumido FROM svc_inversiones;
REVOKE UPDATE ON inversiones.evento_apartado FROM svc_inversiones;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON inversiones.evento_apartado TO svc_inversiones;
REVOKE UPDATE ON kyc.evento_dominio FROM svc_kyc;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON kyc.evento_dominio TO svc_kyc;
REVOKE UPDATE ON kyc.evento_consumido FROM svc_kyc;
REVOKE UPDATE ON kyc.evento_apartado FROM svc_kyc;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON kyc.evento_apartado TO svc_kyc;
REVOKE UPDATE ON notificaciones.evento_dominio FROM svc_notificaciones;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON notificaciones.evento_dominio TO svc_notificaciones;
REVOKE UPDATE ON notificaciones.evento_consumido FROM svc_notificaciones;
REVOKE UPDATE ON notificaciones.evento_apartado FROM svc_notificaciones;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON notificaciones.evento_apartado TO svc_notificaciones;
REVOKE UPDATE ON nucleo_financiero.evento_dominio FROM svc_nucleo_financiero;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON nucleo_financiero.evento_dominio TO svc_nucleo_financiero;
REVOKE UPDATE ON nucleo_financiero.evento_consumido FROM svc_nucleo_financiero;
REVOKE UPDATE ON nucleo_financiero.evento_apartado FROM svc_nucleo_financiero;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON nucleo_financiero.evento_apartado TO svc_nucleo_financiero;
REVOKE UPDATE ON organizador.evento_dominio FROM svc_organizador;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON organizador.evento_dominio TO svc_organizador;
REVOKE UPDATE ON organizador.evento_consumido FROM svc_organizador;
REVOKE UPDATE ON organizador.evento_apartado FROM svc_organizador;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON organizador.evento_apartado TO svc_organizador;
REVOKE UPDATE ON publicidad.evento_dominio FROM svc_publicidad;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON publicidad.evento_dominio TO svc_publicidad;
REVOKE UPDATE ON publicidad.evento_consumido FROM svc_publicidad;
REVOKE UPDATE ON publicidad.evento_apartado FROM svc_publicidad;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON publicidad.evento_apartado TO svc_publicidad;
REVOKE UPDATE ON tarifas.evento_dominio FROM svc_tarifas;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON tarifas.evento_dominio TO svc_tarifas;
REVOKE UPDATE ON tarifas.evento_consumido FROM svc_tarifas;
REVOKE UPDATE ON tarifas.evento_apartado FROM svc_tarifas;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON tarifas.evento_apartado TO svc_tarifas;
REVOKE UPDATE ON tarifas.corrida_de_atrasados FROM svc_tarifas;
GRANT UPDATE (publicados, ultimo_ocurrido_en, ultimo_evento, terminada_en) ON tarifas.corrida_de_atrasados TO svc_tarifas;
REVOKE UPDATE ON transparencia.evento_dominio FROM svc_transparencia;
GRANT UPDATE (publicado_en, estado, intentos, tomado_en, tomado_por, ultimo_error, proximo_intento_en) ON transparencia.evento_dominio TO svc_transparencia;
REVOKE UPDATE ON transparencia.evento_consumido FROM svc_transparencia;
REVOKE UPDATE ON transparencia.evento_apartado FROM svc_transparencia;
GRANT UPDATE (confirmado_por, confirmado_en, vuelto_por, vuelto_en, motivo_vuelta) ON transparencia.evento_apartado TO svc_transparencia;

-- H4.S5.M6 · mientras las tablas AML viejas sigan en `auditoria` (entre el migrate y el contract), su
--   rol dueño ya no las escribe: el dato vive en `cumplimiento`, y una escritura en la vieja se perderia
--   en el contract (F-1 de REV-I7). Solo lectura. Sobre una base nueva o ya contraida no hace nada.
DO $h4s5m6r$
DECLARE t TEXT;
BEGIN
  FOREACH t IN ARRAY ARRAY['regla_cumplimiento', 'lista_restrictiva_externa', 'reporte_operacion_sospechosa', 'alerta_cumplimiento', 'coincidencia_lista'] LOOP
    IF to_regclass(format('auditoria.%I', t)) IS NOT NULL THEN
      EXECUTE format('REVOKE INSERT, UPDATE, DELETE ON auditoria.%I FROM svc_auditoria', t);
    END IF;
  END LOOP;
END $h4s5m6r$;

-- rol_auditor no escribe en ningun lado, nunca.
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA aportes FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA auditoria FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA conversaciones FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA cumplimiento FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA entregas FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA erp FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA garantia FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA grupos FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA identidad FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA inversiones FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA kyc FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA notificaciones FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA nucleo_financiero FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA organizador FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA publicidad FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA tarifas FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA transparencia FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA catalogo FROM rol_auditor;
REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA comun FROM rol_auditor;

-- Las funciones de regla fijan su propio search_path. Viven todas en `aportes`, y una
-- funcion sin `SET search_path` resuelve los nombres con el de QUIEN LA DISPARA: con el
-- de un svc_* (su esquema, catalogo y comun) no encontraba ni las funciones hermanas ni
-- digest() de pgcrypto, y ningun movimiento del libro se podia registrar. Fijarlo es
-- ademas la defensa estandar contra el secuestro de search_path.
DO $busqueda$
DECLARE f RECORD; v_ruta TEXT;
BEGIN
  -- pg_temp va escrito y al final: el orden de busqueda queda completo y a la vista.
  SELECT string_agg(quote_ident(nspname), ', ' ORDER BY nspname) || ', pg_temp' INTO v_ruta
    FROM pg_namespace WHERE nspname !~ '^pg_' AND nspname <> 'information_schema';
  FOR f IN SELECT p.oid::regprocedure AS fn, p.proname AS nombre FROM pg_proc p
             JOIN pg_namespace n ON n.oid = p.pronamespace
            WHERE n.nspname = 'aportes' AND p.prokind = 'f' LOOP
    EXECUTE format('ALTER FUNCTION %s SET search_path = %s', f.fn, v_ruta);
    -- Las reglas cruzan esquemas a proposito (un movimiento de billetera dispara el registro
    -- UIF; crear un grupo valida el contrato del organizador) y el rol que las dispara no
    -- tiene acceso a esas tablas por diseño (invariante 11). Corren con los privilegios del
    -- dueño, con el search_path de arriba fijo. Las fn_seg_* de las politicas de fila NO:
    -- esas leen el contexto de quien consulta.
    IF f.nombre !~ '^fn_seg_' THEN
      EXECUTE format('ALTER FUNCTION %s SECURITY DEFINER', f.fn);
    END IF;
  END LOOP;
  -- Lo mismo para toda otra funcion que sea SECURITY DEFINER o traiga su propio orden. Las de una extension no se tocan.
  FOR f IN SELECT p.oid::regprocedure AS fn, (SELECT substr(c, 13) FROM unnest(p.proconfig) c WHERE c LIKE 'search_path=%') AS propia
             FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
            WHERE (p.prosecdef OR EXISTS (SELECT 1 FROM unnest(p.proconfig) c WHERE c LIKE 'search_path=%')) AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('aportes', 'information_schema')
              AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e') LOOP
    CONTINUE WHEN f.propia ~ '(^|, )pg_temp$';
    EXECUTE format('ALTER FUNCTION %s SET search_path = %s', f.fn,
                   coalesce((SELECT string_agg(parte, ', ' ORDER BY n) FROM unnest(string_to_array(f.propia, ', ')) WITH ORDINALITY u(parte, n)
                              WHERE parte <> 'pg_temp') || ', pg_temp', v_ruta));
  END LOOP;
END $busqueda$;

-- Los roles de servicio no crean objetos propios en la base, tampoco temporales. Quien aplica el esquema si.
DO $crear$
BEGIN
  EXECUTE format('GRANT TEMPORARY ON DATABASE %I TO %I', current_database(), current_user);
  EXECUTE format('REVOKE TEMPORARY ON DATABASE %I FROM PUBLIC', current_database());
  REVOKE CREATE ON SCHEMA public FROM PUBLIC;
END $crear$;
