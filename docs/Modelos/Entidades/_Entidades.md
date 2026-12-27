---
tags:
  - moc
  - indice
entidades: 407
---

# Índice de entidades

Las **407 tablas** del modelo, agrupadas por módulo. «Sal.» y «Ent.» son claves foráneas salientes y entrantes.

[[Index|← Índice general]] · [[_Relaciones|Relaciones →]]

## 01 — Identidad, Usuarios y Seguridad

> Saber con certeza a quién le estás confiando plata ajena · [[01_identidad_usuarios|ficha de negocio]] · [[_Entidades 01|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[usuario]] | 18 | 0 | 287 | muy conectada |
| [[direccion_usuario]] | 8 | 1 | 0 | — |
| [[perfil_financiero]] | 8 | 1 | 0 | — |
| [[credencial_acceso]] | 8 | 1 | 0 | — |
| [[historial_credencial]] | 4 | 1 | 0 | — |
| [[politica_token]] | 12 | 0 | 0 | — |
| [[token_verificacion]] | 31 | 4 | 10 | muy conectada |
| [[intento_validacion_token]] | 7 | 1 | 0 | — |
| [[factor_mfa]] | 9 | 1 | 0 | — |
| [[dispositivo]] | 11 | 1 | 4 | — |
| [[sesion]] | 11 | 2 | 1 | — |
| [[intento_autenticacion]] | 10 | 1 | 0 | — |
| [[bloqueo_cuenta]] | 7 | 2 | 0 | — |
| [[restriccion_usuario]] | 10 | 2 | 0 | — |
| [[alcance_invitacion]] | 10 | 1 | 0 | — |
| [[referencia_personal]] | 7 | 1 | 0 | — |
| [[rol]] | 10 | 1 | 4 | — |
| [[solicitud_cambio_rol]] | 11 | 3 | 0 | — |
| [[cuenta_servicio]] | 12 | 4 | 0 | — |
| [[permiso]] | 8 | 0 | 1 | — |
| [[par_incompatible]] | 4 | 2 | 0 | — |
| [[usuario_interno]] | 7 | 1 | 0 | — |
| [[rol_permiso]] | 3 | 2 | 0 | — |
| [[asignacion_rol]] | 10 | 3 | 0 | — |
| [[consentimiento]] | 11 | 1 | 0 | — |
| [[preferencia_notificacion]] | 12 | 1 | 0 | — |
| [[reputacion_usuario]] | 11 | 1 | 0 | — |
| [[solicitud_baja]] | 6 | 1 | 0 | — |
| [[progreso_tutorial]] | 11 | 1 | 0 | — |
| [[politica_medida_cuenta]] | 10 | 1 | 1 | — |
| [[expediente_medida_cuenta]] | 27 | 5 | 3 | muy conectada |
| [[evidencia_medida_cuenta]] | 7 | 2 | 0 | — |
| [[historial_estado_medida_cuenta]] | 7 | 2 | 0 | — |
| [[apelacion_medida_cuenta]] | 10 | 3 | 0 | — |
| [[evidencia_step_up_consumida]] | 6 | 1 | 0 | — |
| [[desafio_step_up]] | 13 | 1 | 0 | — |
| [[tope_de_consulta]] | 5 | 1 | 0 | — |
| [[envio_de_correo]] | 7 | 1 | 0 | — |
| [[solicitud_recuperacion_acceso]] | 15 | 4 | 0 | — |

## 02 — Grupos, Cupos, Turnos y Gobernanza

> Reglas del juego, orden de cobro y decisiones colectivas · [[02_grupos_turnos|ficha de negocio]] · [[_Entidades 02|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[grupo]] | 28 | 1 | 45 | muy conectada |
| [[alta_grupo]] | 7 | 0 | 0 | — |
| [[configuracion_grupo]] | 8 | 3 | 0 | — |
| [[reglamento_grupo]] | 10 | 2 | 1 | — |
| [[aceptacion_reglamento]] | 7 | 3 | 0 | — |
| [[historial_estado_grupo]] | 7 | 2 | 0 | — |
| [[participante]] | 13 | 3 | 24 | muy conectada |
| [[cupo]] | 8 | 2 | 7 | muy conectada |
| [[traspaso_cupo]] | 11 | 4 | 0 | — |
| [[solicitud_retiro]] | 13 | 2 | 0 | — |
| [[solicitud_ingreso]] | 15 | 4 | 0 | — |
| [[decision_ingreso]] | 16 | 0 | 0 | — |
| [[sustitucion_administrador]] | 10 | 0 | 0 | — |
| [[enlace_grupo]] | 8 | 2 | 1 | — |
| [[invitacion]] | 16 | 3 | 0 | — |
| [[periodo]] | 13 | 1 | 6 | — |
| [[turno]] | 13 | 3 | 2 | — |
| [[sorteo_turnos]] | 14 | 2 | 0 | — |
| [[snapshot_sorteo]] | 10 | 0 | 0 | — |
| [[calificacion_turno]] | 13 | 3 | 0 | — |
| [[dia_no_habil]] | 5 | 1 | 0 | — |
| [[postulacion_emparejamiento]] | 11 | 1 | 1 | — |
| [[criterio_emparejamiento]] | 8 | 0 | 1 | — |
| [[propuesta_grupo]] | 10 | 2 | 2 | — |
| [[propuesta_postulacion]] | 4 | 2 | 0 | — |
| [[acuerdo]] | 16 | 2 | 7 | muy conectada |
| [[voto_participante]] | 7 | 2 | 0 | — |

## 03 — Aportes, Pagos QR y Conciliación

> Que "pagué" signifique "el banco lo confirmó" · [[03_aportes_pagos_qr|ficha de negocio]] · [[_Entidades 03|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[politica_mora]] | 10 | 1 | 2 | — |
| [[obligacion_aporte]] | 23 | 7 | 8 | muy conectada |
| [[preferencia_pago_automatico]] | 5 | 1 | 0 | — |
| [[corrida_pago_automatico]] | 9 | 1 | 0 | — |
| [[plan_regularizacion]] | 7 | 2 | 2 | — |
| [[proveedor_pago]] | 13 | 0 | 9 | muy conectada |
| [[orden_cobro]] | 14 | 2 | 5 | — |
| [[qr_cobro]] | 9 | 1 | 0 | — |
| [[enlace_pago_rapido]] | 6 | 2 | 0 | — |
| [[intento_pago]] | 10 | 1 | 1 | — |
| [[pago]] | 18 | 4 | 10 | muy conectada |
| [[constancia_pago]] | 7 | 1 | 0 | — |
| [[reembolso]] | 12 | 3 | 1 | — |
| [[historial_estado_pago]] | 6 | 1 | 0 | — |
| [[historial_estado_webhook]] | 7 | 1 | 0 | — |
| [[historial_estado_reembolso]] | 7 | 2 | 0 | — |
| [[disputa_pago]] | 11 | 1 | 0 | — |
| [[extracto_bancario]] | 11 | 2 | 1 | — |
| [[movimiento_bancario]] | 9 | 1 | 2 | — |
| [[conciliacion]] | 9 | 3 | 1 | — |
| [[excepcion_conciliacion]] | 11 | 2 | 0 | — |
| [[pago_sin_aplicar]] | 14 | 4 | 1 | — |
| [[resolucion_pago_sin_aplicar]] | 11 | 1 | 0 | — |
| [[webhook_pasarela]] | 13 | 2 | 0 | — |
| [[webhook_clave]] | 4 | 0 | 0 | — |
| [[tipo_cambio]] | 8 | 0 | 0 | — |
| [[cuenta_contable]] | 12 | 3 | 13 | muy conectada |
| [[asiento_contable]] | 11 | 4 | 14 | append-only, muy conectada |
| [[movimiento_contable]] | 7 | 2 | 0 | append-only |
| [[hecho_contable_recibido]] | 15 | 0 | 0 | — |
| [[control_saldo_contable]] | 5 | 0 | 0 | — |
| [[cierre_diario]] | 11 | 1 | 1 | — |

## 04 — Entregas de Fondo

> Que la bolsa llegue completa, a la persona correcta, una sola vez · [[04_entregas_fondo|ficha de negocio]] · [[_Entidades 04|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[entrega_fondo]] | 23 | 8 | 11 | muy conectada |
| [[deduccion_entrega]] | 10 | 1 | 1 | — |
| [[regla_entrega]] | 8 | 0 | 1 | — |
| [[validacion_pre_entrega]] | 10 | 3 | 0 | — |
| [[cuenta_bancaria_beneficiario]] | 18 | 1 | 3 | — |
| [[orden_desembolso]] | 19 | 3 | 1 | — |
| [[intento_desembolso]] | 9 | 1 | 0 | — |
| [[confirmacion_recepcion]] | 10 | 2 | 0 | — |
| [[incidencia_entrega]] | 15 | 3 | 0 | — |
| [[historial_estado_entrega]] | 7 | 2 | 0 | — |
| [[fondeo_entrega]] | 15 | 3 | 0 | — |
| [[evidencia_step_up_entrega]] | 7 | 2 | 0 | — |
| [[pedido_refondeo]] | 5 | 2 | 0 | — |
| [[turno_del_grupo]] | 8 | 0 | 0 | — |
| [[verificacion_cuenta_destino]] | 13 | 3 | 1 | — |

## 05 — Notificaciones y Comunicaciones

> WhatsApp como canal real de cobro, sin spam ni doble aviso · [[05_notificaciones|ficha de negocio]] · [[_Entidades 05|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[evento_notificable]] | 12 | 0 | 3 | — |
| [[plantilla_mensaje]] | 9 | 1 | 1 | — |
| [[version_plantilla]] | 17 | 1 | 1 | — |
| [[proveedor_mensajeria]] | 11 | 0 | 2 | — |
| [[cambio_proveedor]] | 13 | 1 | 0 | — |
| [[evidencia_step_up_mensajeria]] | 7 | 1 | 0 | — |
| [[canal_vinculado]] | 13 | 1 | 2 | — |
| [[lista_supresion]] | 8 | 0 | 0 | — |
| [[notificacion]] | 11 | 2 | 5 | — |
| [[envio_notificacion]] | 22 | 4 | 3 | — |
| [[evento_entrega_mensaje]] | 8 | 1 | 0 | — |
| [[cola_envio]] | 6 | 1 | 0 | — |
| [[cola_muerta]] | 6 | 1 | 0 | — |
| [[enlace_pago_notificado]] | 9 | 3 | 0 | — |
| [[respuesta_entrante]] | 8 | 2 | 0 | — |
| [[programacion_recordatorio]] | 9 | 2 | 0 | — |
| [[bandeja_entrada]] | 9 | 2 | 0 | — |
| [[aviso_interno]] | 11 | 1 | 0 | — |
| [[campana_push]] | 18 | 2 | 0 | — |
| [[destinatario_campana]] | 11 | 2 | 0 | — |
| [[permiso_marketing]] | 6 | 1 | 0 | — |
| [[politica_marketing]] | 10 | 3 | 0 | — |
| [[propuesta_politica_marketing]] | 11 | 2 | 0 | — |
| [[senal_de_vida]] | 3 | 0 | 0 | — |

## 06 — Transparencia y Reputación

> Que nadie tenga que "creerle" al organizador · [[06_transparencia_reputacion|ficha de negocio]] · [[_Entidades 06|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[modelo_scoring]] | 12 | 0 | 4 | — |
| [[peso_factor]] | 7 | 1 | 0 | — |
| [[regla_impacto_evento]] | 8 | 1 | 0 | — |
| [[evento_reputacion]] | 15 | 4 | 1 | append-only |
| [[puntaje_reputacion]] | 18 | 2 | 1 | — |
| [[componente_score]] | 7 | 1 | 0 | — |
| [[snapshot_reputacion]] | 7 | 1 | 1 | — |
| [[certificado_reputacion]] | 10 | 2 | 0 | — |
| [[insignia_logro]] | 6 | 0 | 1 | — |
| [[insignia_otorgada]] | 6 | 2 | 0 | — |
| [[logro_de_grupo]] | 6 | 1 | 0 | — |
| [[logro_pendiente]] | 9 | 1 | 0 | — |
| [[etapa]] | 7 | 1 | 1 | — |
| [[desbloqueo_etapa]] | 6 | 1 | 0 | — |
| [[metrica_grupo]] | 9 | 2 | 0 | — |
| [[bloque_transparencia]] | 11 | 1 | 1 | — |
| [[registro_sellado]] | 7 | 1 | 0 | append-only |
| [[verificacion_publica]] | 9 | 0 | 0 | — |
| [[resena_participante]] | 10 | 4 | 0 | — |
| [[alerta_riesgo]] | 10 | 0 | 0 | — |

## 07 — Organizador y Automatización

> Administrar es un rol, no un negocio: el organizador no cobra ni custodia · [[07_organizador_automatizacion|ficha de negocio]] · [[_Entidades 07|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[organizador]] | 16 | 1 | 3 | — |
| [[evaluacion_desempeno]] | 13 | 1 | 2 | — |
| [[metrica_organizador]] | 7 | 1 | 0 | — |
| [[sancion_organizador]] | 9 | 3 | 1 | — |
| [[apelacion_sancion_org]] | 9 | 2 | 0 | — |
| [[regla_automatizacion]] | 10 | 0 | 1 | — |
| [[tarea_automatizada]] | 8 | 2 | 1 | — |
| [[ejecucion_tarea]] | 8 | 1 | 0 | — |

## 08 — Garantía, Incumplimiento, Cobranza y Sanciones

> El grupo no se detiene, pero la deuda no se perdona sola · [[08_garantia_incumplimiento|ficha de negocio]] · [[_Entidades 08|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[fondo_garantia]] | 13 | 2 | 4 | — |
| [[movimiento_fondo]] | 12 | 3 | 2 | append-only |
| [[reverso_sin_recargo]] | 5 | 0 | 0 | — |
| [[devolucion_sin_saldo]] | 9 | 1 | 0 | — |
| [[devolucion_fondo]] | 9 | 2 | 0 | — |
| [[registro_incumplimiento]] | 32 | 10 | 12 | append-only, muy conectada |
| [[evidencia_incumplimiento]] | 10 | 2 | 0 | — |
| [[historial_estado_incumplimiento]] | 10 | 2 | 0 | append-only |
| [[constancia_aviso_expediente]] | 8 | 1 | 0 | — |
| [[acceso_de_persona]] | 6 | 1 | 0 | — |
| [[aviso_de_mora]] | 16 | 1 | 0 | — |
| [[descargo_participante]] | 10 | 3 | 0 | — |
| [[historial_incumplimiento_usuario]] | 14 | 1 | 0 | — |
| [[lista_restriccion_interna]] | 11 | 3 | 0 | — |
| [[score_riesgo_incumplimiento]] | 8 | 2 | 0 | — |
| [[alerta_temprana]] | 8 | 2 | 0 | — |
| [[estrategia_cobranza]] | 12 | 0 | 1 | — |
| [[gestion_cobranza]] | 12 | 3 | 3 | — |
| [[accion_cobranza]] | 11 | 3 | 0 | — |
| [[promesa_pago]] | 10 | 2 | 0 | — |
| [[acuerdo_quita]] | 10 | 3 | 0 | — |
| [[cobertura_incumplimiento]] | 16 | 7 | 2 | muy conectada |
| [[deuda_participante]] | 18 | 5 | 3 | muy conectada |
| [[subrogacion]] | 8 | 2 | 0 | — |
| [[abono_recuperacion]] | 14 | 5 | 0 | append-only |
| [[castigo_deuda]] | 9 | 3 | 0 | — |
| [[politica_sancion]] | 8 | 1 | 3 | — |
| [[matriz_sancion]] | 10 | 1 | 1 | — |
| [[sancion]] | 16 | 6 | 1 | — |
| [[apelacion_sancion]] | 12 | 3 | 0 | — |
| [[reemplazo_participante]] | 12 | 6 | 1 | — |
| [[candidato_reemplazo]] | 7 | 2 | 0 | — |
| [[disolucion_anticipada]] | 11 | 2 | 1 | — |
| [[liquidacion_participante]] | 8 | 2 | 0 | — |

## 09 — Auditoría, Reportes y Cumplimiento

> Poder demostrar todo lo anterior ante un reclamo o un regulador · [[09_auditoria_reportes|ficha de negocio]] · [[_Entidades 09|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[bitacora_evento]] | 21 | 3 | 0 | append-only |
| [[registro_acceso_datos]] | 10 | 2 | 0 | append-only |
| [[politica_retencion]] | 7 | 0 | 1 | — |
| [[ficha_gobierno_tabla]] | 12 | 1 | 0 | — |
| [[revision_columna]] | 10 | 0 | 0 | — |
| [[definicion_reporte]] | 11 | 0 | 2 | — |
| [[ejecucion_reporte]] | 12 | 3 | 1 | — |
| [[exportacion_reporte]] | 11 | 1 | 0 | — |
| [[programacion_reporte]] | 10 | 1 | 0 | — |
| [[definicion_indicador]] | 11 | 0 | 2 | — |
| [[indicador_kpi]] | 19 | 1 | 0 | — |
| [[indicador_publicado]] | 8 | 1 | 0 | — |
| [[tablero]] | 8 | 0 | 2 | — |
| [[tarjeta_de_tablero]] | 5 | 1 | 0 | — |
| [[area_de_tablero]] | 3 | 1 | 0 | — |
| [[indicador_sin_valor]] | 7 | 0 | 0 | — |
| [[umbral_operativo]] | 6 | 0 | 0 | — |
| [[catalogo_operativo]] | 12 | 0 | 1 | — |
| [[elemento_catalogo_operativo]] | 14 | 2 | 0 | — |
| [[solicitud_datos_personales]] | 10 | 2 | 1 | — |
| [[proceso_anonimizacion]] | 8 | 2 | 0 | — |
| [[ticket_soporte]] | 13 | 2 | 1 | — |
| [[incidente_operativo]] | 15 | 0 | 3 | — |
| [[disponibilidad_servicio_dia]] | 7 | 0 | 0 | — |
| [[grupo_error_cliente]] | 15 | 0 | 1 | — |
| [[sesion_error_cliente]] | 8 | 1 | 0 | — |
| [[despliegue_registrado]] | 11 | 0 | 0 | — |
| [[respaldo_registrado]] | 11 | 0 | 0 | — |

## 10 — Billetera, Custodia y Dinero Electrónico

> El saldo no se guarda: se deriva, y todos los días cuadra contra el banco · [[10_billetera_custodia|ficha de negocio]] · [[_Entidades 10|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[politica_billetera]] | 11 | 1 | 1 | — |
| [[cuenta_billetera]] | 19 | 4 | 16 | muy conectada |
| [[saldo_diario_billetera]] | 9 | 1 | 0 | append-only |
| [[transaccion_billetera]] | 22 | 5 | 20 | append-only, muy conectada |
| [[movimiento_billetera]] | 10 | 2 | 0 | append-only |
| [[retencion_saldo]] | 14 | 3 | 2 | — |
| [[reverso_transaccion]] | 10 | 3 | 1 | — |
| [[solicitud_reverso]] | 13 | 5 | 0 | — |
| [[instrumento_fondeo]] | 17 | 1 | 2 | — |
| [[evidencia_mfa_consumida]] | 5 | 1 | 0 | — |
| [[orden_recarga]] | 21 | 5 | 1 | — |
| [[orden_retiro]] | 21 | 7 | 1 | muy conectada |
| [[reparto_del_cierre]] | 14 | 1 | 0 | — |
| [[cierre_de_grupo]] | 8 | 0 | 0 | — |
| [[devolucion_de_movimiento]] | 8 | 2 | 0 | — |
| [[transferencia_p2p]] | 11 | 5 | 0 | — |
| [[cuenta_custodia]] | 14 | 0 | 2 | — |
| [[movimiento_custodia]] | 11 | 2 | 0 | append-only |
| [[conciliacion_custodia]] | 13 | 3 | 1 | — |
| [[descuadre_custodia]] | 12 | 3 | 0 | — |
| [[limite_operativo_billetera]] | 11 | 0 | 1 | — |
| [[consumo_limite]] | 8 | 2 | 0 | — |
| [[respuesta_idempotente]] | 9 | 1 | 0 | — |
| [[regla_antifraude]] | 10 | 1 | 0 | — |
| [[evaluacion_antifraude]] | 11 | 3 | 0 | — |
| [[bloqueo_saldo]] | 16 | 4 | 1 | — |
| [[estado_cuenta_billetera]] | 18 | 2 | 0 | — |
| [[certificado_saldo]] | 10 | 2 | 0 | — |
| [[solicitud_cierre_billetera]] | 10 | 3 | 0 | — |
| [[discrepancia_proveedor]] | 11 | 0 | 0 | — |
| [[recarga_sin_acreditar]] | 13 | 4 | 1 | — |
| [[resolucion_recarga_sin_acreditar]] | 11 | 1 | 0 | — |
| [[qr_transferencia]] | 11 | 2 | 0 | — |

## 11 — Tarifas, Comisiones, Impuestos y Facturación

> La política de cobro es dato, no código: se cambia con un seeder · [[11_tarifas_comisiones|ficha de negocio]] · [[_Entidades 11|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[catalogo_hecho_generador]] | 8 | 0 | 1 | — |
| [[tarifario]] | 16 | 2 | 9 | muy conectada |
| [[politica_redondeo]] | 6 | 0 | 1 | — |
| [[concepto_tarifa]] | 22 | 4 | 3 | — |
| [[regla_tarifa]] | 12 | 1 | 0 | — |
| [[segmento_comercial]] | 6 | 0 | 1 | — |
| [[asignacion_tarifario]] | 11 | 5 | 0 | — |
| [[tarifa_congelada_grupo]] | 8 | 3 | 0 | — |
| [[parametro_financiero]] | 5 | 0 | 2 | — |
| [[version_parametro]] | 18 | 1 | 1 | — |
| [[parametro_congelado_grupo]] | 6 | 2 | 0 | — |
| [[simulacion_tarifa]] | 8 | 2 | 0 | — |
| [[cambio_tarifario]] | 13 | 3 | 0 | — |
| [[cotizacion_comision]] | 17 | 2 | 1 | — |
| [[devengo_comision]] | 20 | 7 | 6 | append-only, muy conectada |
| [[cargo_comision]] | 12 | 4 | 0 | — |
| [[campana_promocional]] | 11 | 1 | 2 | — |
| [[aplicacion_promocion]] | 5 | 2 | 0 | — |
| [[devolucion_comision]] | 17 | 6 | 2 | muy conectada |
| [[cuenta_por_cobrar_comision]] | 10 | 3 | 0 | — |
| [[impuesto]] | 9 | 1 | 1 | — |
| [[calculo_impuesto]] | 8 | 2 | 0 | — |
| [[datos_facturacion]] | 9 | 1 | 1 | — |
| [[lote_envio_sin]] | 8 | 0 | 1 | — |
| [[evento_significativo_sin]] | 14 | 1 | 1 | — |
| [[factura_electronica]] | 26 | 5 | 2 | — |
| [[nota_credito_debito]] | 9 | 2 | 0 | — |
| [[liquidacion_ingresos]] | 18 | 2 | 1 | — |
| [[costo_proveedor_operacion]] | 12 | 3 | 0 | — |

## 12 — Cumplimiento Regulatorio y Consumidor Financiero

> Que una inspección se responda con consultas, no armando carpetas · [[12_cumplimiento_asfi|ficha de negocio]] · [[_Entidades 12|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[matriz_riesgo_lft]] | 10 | 1 | 2 | — |
| [[factor_riesgo_evaluado]] | 8 | 2 | 0 | — |
| [[calificacion_riesgo_cliente]] | 13 | 3 | 2 | — |
| [[debida_diligencia]] | 14 | 4 | 0 | — |
| [[perfil_transaccional]] | 12 | 1 | 1 | — |
| [[desvio_perfil]] | 12 | 3 | 0 | — |
| [[declaracion_pep]] | 12 | 2 | 0 | — |
| [[beneficiario_final]] | 9 | 1 | 0 | — |
| [[declaracion_origen_fondos]] | 13 | 3 | 1 | — |
| [[revision_periodica_kyc]] | 8 | 3 | 0 | — |
| [[expediente_cliente]] | 9 | 2 | 0 | — |
| [[regla_monitoreo_lft]] | 14 | 1 | 1 | — |
| [[alerta_monitoreo_lft]] | 14 | 6 | 1 | — |
| [[caso_investigacion_lft]] | 15 | 4 | 1 | — |
| [[umbral_reporte_uif]] | 13 | 0 | 1 | — |
| [[registro_operacion_relevante]] | 25 | 6 | 1 | append-only |
| [[operacion_evaluada_uif]] | 16 | 0 | 0 | — |
| [[catalogo_reporte_regulatorio]] | 10 | 0 | 1 | — |
| [[reporte_regulatorio]] | 16 | 4 | 2 | — |
| [[envio_regulatorio]] | 10 | 2 | 1 | — |
| [[observacion_regulatoria]] | 13 | 2 | 0 | — |
| [[requerimiento_autoridad]] | 17 | 5 | 0 | — |
| [[contrato_adhesion]] | 13 | 1 | 1 | — |
| [[aceptacion_contrato]] | 9 | 4 | 0 | — |
| [[documento_publicado]] | 9 | 1 | 0 | — |
| [[punto_reclamo]] | 7 | 1 | 1 | — |
| [[reclamo_cliente]] | 27 | 5 | 2 | — |
| [[instancia_reclamo]] | 9 | 1 | 0 | — |
| [[evento_riesgo_operativo]] | 18 | 2 | 2 | append-only |
| [[control_interno]] | 10 | 1 | 1 | — |
| [[prueba_control]] | 9 | 2 | 0 | — |
| [[hallazgo_auditoria]] | 10 | 1 | 1 | — |
| [[plan_accion_riesgo]] | 10 | 3 | 0 | — |
| [[evaluacion_riesgo_producto]] | 10 | 1 | 0 | — |
| [[oficial_cumplimiento]] | 8 | 1 | 0 | — |
| [[capacitacion_cumplimiento]] | 10 | 1 | 0 | — |
| [[licencia_regulatoria]] | 14 | 1 | 1 | — |
| [[entorno_prueba_regulado]] | 12 | 1 | 0 | — |
| [[comite_gobierno]] | 6 | 0 | 1 | — |
| [[acta_comite]] | 11 | 2 | 3 | append-only |
| [[politica_interna]] | 13 | 2 | 1 | — |
| [[designacion_regulatoria]] | 10 | 2 | 0 | — |
| [[activo_informacion]] | 14 | 3 | 1 | — |
| [[incidente_seguridad]] | 18 | 4 | 0 | — |
| [[plan_continuidad]] | 10 | 2 | 1 | — |
| [[prueba_continuidad]] | 11 | 3 | 0 | — |
| [[contrato_tercero]] | 18 | 1 | 2 | — |
| [[evaluacion_tercero]] | 9 | 2 | 0 | — |
| [[regla_cumplimiento]] | 10 | 0 | 1 | — |
| [[alerta_cumplimiento]] | 15 | 5 | 0 | — |
| [[reporte_operacion_sospechosa]] | 10 | 2 | 2 | — |
| [[lista_restrictiva_externa]] | 5 | 0 | 1 | — |
| [[coincidencia_lista]] | 8 | 3 | 0 | — |
| [[cribado_contraparte]] | 13 | 2 | 0 | — |

## 13 — Contabilidad Financiera y ERP

> Que cerrar un mes no dependa de un Excel armado a mano · [[13_contabilidad_erp|ficha de negocio]] · [[_Entidades 13|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[ejercicio_fiscal]] | 7 | 1 | 2 | — |
| [[periodo_contable]] | 7 | 1 | 5 | — |
| [[cierre_periodo_contable]] | 8 | 2 | 0 | append-only |
| [[centro_costo]] | 5 | 0 | 4 | — |
| [[presupuesto]] | 8 | 4 | 1 | — |
| [[partida_presupuestaria]] | 8 | 4 | 1 | — |
| [[tercero_comercial]] | 10 | 2 | 3 | — |
| [[orden_compra]] | 11 | 4 | 1 | — |
| [[factura_proveedor]] | 17 | 7 | 4 | append-only, muy conectada |
| [[pago_a_proveedor]] | 10 | 3 | 0 | append-only |
| [[cuenta_por_cobrar]] | 11 | 1 | 2 | append-only |
| [[cobro_cuenta_por_cobrar]] | 9 | 3 | 0 | append-only |
| [[categoria_activo_fijo]] | 8 | 3 | 1 | — |
| [[activo_fijo]] | 13 | 3 | 1 | — |
| [[depreciacion_activo]] | 7 | 3 | 0 | append-only |
| [[asiento_plantilla]] | 7 | 1 | 1 | — |
| [[linea_plantilla_asiento]] | 6 | 2 | 0 | — |
| [[estado_financiero_generado]] | 7 | 2 | 0 | append-only |
| [[aprobacion_factura_proveedor]] | 4 | 2 | 0 | append-only |
| [[reconfirmacion_de_autor]] | 6 | 1 | 0 | append-only |
| [[anulacion_de_documento]] | 8 | 1 | 1 | append-only |
| [[resolucion_de_anulacion]] | 5 | 2 | 0 | append-only |
| [[ejecucion_presupuestaria]] | 7 | 2 | 0 | append-only |
| [[enlace_asiento_documento]] | 6 | 1 | 0 | append-only |

## 14 — Publicidad y Campañas

> Que un partner se anuncie dentro de la app sin inventar un segundo cobro · [[14_publicidad_campanas|ficha de negocio]] · [[_Entidades 14|índice del módulo]]

| Tabla | Columnas | Sal. | Ent. | Notas |
| --- | --: | --: | --: | --- |
| [[socio_comercial]] | 14 | 2 | 14 | muy conectada |
| [[anunciante]] | 8 | 1 | 2 | — |
| [[cuenta_publicitaria]] | 8 | 1 | 2 | — |
| [[campana_publicitaria]] | 13 | 2 | 2 | — |
| [[segmento_audiencia]] | 6 | 1 | 1 | — |
| [[espacio_publicitario]] | 6 | 0 | 1 | — |
| [[conjunto_anuncios]] | 11 | 3 | 1 | — |
| [[pieza_creativa]] | 9 | 1 | 5 | — |
| [[publicacion_comercial]] | 13 | 3 | 5 | muy conectada |
| [[compra_a_aliado]] | 24 | 6 | 4 | muy conectada |
| [[sucursal_socio]] | 13 | 1 | 1 | — |
| [[publicacion_imagen]] | 7 | 2 | 0 | — |
| [[publicacion_guardada]] | 5 | 2 | 0 | — |
| [[codigo_de_entrega]] | 8 | 1 | 0 | — |
| [[representante_socio_comercial]] | 11 | 3 | 2 | — |
| [[permiso_usuario_socio]] | 7 | 3 | 0 | — |
| [[sucursal_usuario_socio]] | 7 | 3 | 0 | — |
| [[beneficiario_final_socio]] | 13 | 2 | 0 | — |
| [[representante_legal_anterior]] | 4 | 2 | 0 | — |
| [[actuacion_expediente_kyb]] | 5 | 2 | 0 | — |
| [[paquete_socio]] | 17 | 2 | 2 | — |
| [[paquete_socio_categoria]] | 5 | 2 | 0 | — |
| [[paquete_asignado_socio]] | 8 | 3 | 0 | — |
| [[expediente_kyb_socio]] | 15 | 3 | 0 | — |
| [[documento_socio_comercial]] | 11 | 2 | 0 | — |
| [[importacion_catalogo]] | 15 | 3 | 1 | — |
| [[fila_importacion_catalogo]] | 7 | 2 | 0 | — |
| [[termino_sentimiento]] | 6 | 0 | 0 | — |
| [[categoria_comercial]] | 7 | 0 | 2 | — |
| [[resena_compra]] | 17 | 5 | 1 | — |
| [[denuncia_resena]] | 8 | 2 | 0 | — |
| [[sugerencia_socio]] | 11 | 3 | 0 | — |
| [[compra_a_aliado_operacion]] | 5 | 1 | 0 | — |
| [[revision_creativa]] | 6 | 2 | 0 | — |
| [[anuncio]] | 6 | 2 | 1 | — |
| [[impresion_anuncio]] | 7 | 2 | 2 | append-only |
| [[clic_anuncio]] | 8 | 2 | 1 | append-only |
| [[conversion_anuncio]] | 6 | 2 | 0 | append-only |
| [[factura_publicidad]] | 9 | 3 | 1 | append-only |
| [[linea_factura_publicidad]] | 7 | 2 | 0 | append-only |

## Tablas append-only

No admiten `UPDATE` ni `DELETE`; se corrigen con el movimiento inverso:

[[abono_recuperacion]] · [[acta_comite]] · [[anulacion_de_documento]] · [[aprobacion_factura_proveedor]] · [[asiento_contable]] · [[bitacora_evento]] · [[cierre_periodo_contable]] · [[clic_anuncio]] · [[cobro_cuenta_por_cobrar]] · [[conversion_anuncio]] · [[cuenta_por_cobrar]] · [[depreciacion_activo]] · [[devengo_comision]] · [[ejecucion_presupuestaria]] · [[enlace_asiento_documento]] · [[estado_financiero_generado]] · [[evento_reputacion]] · [[evento_riesgo_operativo]] · [[factura_proveedor]] · [[factura_publicidad]] · [[historial_estado_incumplimiento]] · [[impresion_anuncio]] · [[linea_factura_publicidad]] · [[movimiento_billetera]] · [[movimiento_contable]] · [[movimiento_custodia]] · [[movimiento_fondo]] · [[pago_a_proveedor]] · [[reconfirmacion_de_autor]] · [[registro_acceso_datos]] · [[registro_incumplimiento]] · [[registro_operacion_relevante]] · [[registro_sellado]] · [[resolucion_de_anulacion]] · [[saldo_diario_billetera]] · [[transaccion_billetera]]

