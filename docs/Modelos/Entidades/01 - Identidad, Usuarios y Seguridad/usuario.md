---
tags:
  - entidad
  - modulo/01-identidad-usuarios-y-seguridad
tabla: usuario
clase: Usuario
modulo: "01 — Identidad, Usuarios y Seguridad"
estereotipo: Raíz de agregado
clave_primaria: [id]
columnas: 18
fk_salientes: 0
fk_entrantes: 287
append_only: false
---

# `usuario`

> Módulo [[01_identidad_usuarios|01 — Identidad, Usuarios y Seguridad]] · clase `Usuario` · Raíz de agregado

## Columnas

| Columna | Tipo | Clave | Nulo | Anotaciones |
| --- | --- | --- | :-: | --- |
| `id` | UUID | PK | no | PK |
| `codigo_publico` | VARCHAR(12) | UQ | no | UQ |
| `nombres` | VARCHAR(80) | — | no | — |
| `apellidos` | VARCHAR(80) | — | no | — |
| `telefono_e164` | VARCHAR(20) | UQ IDX | no | UQ, IDX |
| `correo` | VARCHAR(150) | UQ | sí | UQ, NULL |
| `fecha_nacimiento` | DATE | — | sí | NULL |
| `estado` | VARCHAR(25) | — | no | CK |
| `nivel_kyc` | VARCHAR(15) | — | no | CK |
| `idioma` | VARCHAR(10) | — | no | — |
| `zona_horaria` | VARCHAR(40) | — | no | — |
| `url_avatar` | VARCHAR(255) | — | sí | NULL |
| `telefono_verificado_en` | TIMESTAMPTZ | — | sí | NULL |
| `correo_verificado_en` | TIMESTAMPTZ | — | sí | NULL |
| `ultimo_acceso_en` | TIMESTAMPTZ | — | sí | NULL |
| `fecha_registro` | TIMESTAMPTZ | — | no | — |
| `eliminado_en` | TIMESTAMPTZ | — | sí | NULL |
| `version` | INTEGER | — | no | — |

## Referenciada por

| Entidad | Columna | Módulo | Relación |
| --- | --- | :-: | --- |
| [[abono_recuperacion]] | `registrado_por` | ↗ 08 | [[abono_recuperacion.registrado_por → usuario]] |
| [[acceso_de_persona]] | `usuario_id` | ↗ 08 | [[acceso_de_persona.usuario_id → usuario]] |
| [[accion_cobranza]] | `ejecutada_por` | ↗ 08 | [[accion_cobranza.ejecutada_por → usuario]] |
| [[aceptacion_contrato]] | `usuario_id` | ↗ 12 | [[aceptacion_contrato.usuario_id → usuario]] |
| [[acta_comite]] | `elaborada_por` | ↗ 12 | [[acta_comite.elaborada_por → usuario]] |
| [[activo_informacion]] | `custodio_id` | ↗ 12 | [[activo_informacion.custodio_id → usuario]] |
| [[activo_informacion]] | `propietario_id` | ↗ 12 | [[activo_informacion.propietario_id → usuario]] |
| [[actuacion_expediente_kyb]] | `realizada_por` | ↗ 14 | [[actuacion_expediente_kyb.realizada_por → usuario]] |
| [[acuerdo]] | `propuesto_por` | ↗ 02 | [[acuerdo.propuesto_por → usuario]] |
| [[acuerdo_quita]] | `aprobado_por` | ↗ 08 | [[acuerdo_quita.aprobado_por → usuario]] |
| [[alerta_cumplimiento]] | `analista_id` | ↗ 12 | [[alerta_cumplimiento.analista_id → usuario]] |
| [[alerta_cumplimiento]] | `usuario_id` | ↗ 12 | [[alerta_cumplimiento.usuario_id → usuario]] |
| [[alerta_monitoreo_lft]] | `asignada_a` | ↗ 12 | [[alerta_monitoreo_lft.asignada_a → usuario]] |
| [[alerta_monitoreo_lft]] | `usuario_id` | ↗ 12 | [[alerta_monitoreo_lft.usuario_id → usuario]] |
| [[alerta_temprana]] | `usuario_id` | ↗ 08 | [[alerta_temprana.usuario_id → usuario]] |
| [[anulacion_de_documento]] | `solicitada_por` | ↗ 13 | [[anulacion_de_documento.solicitada_por → usuario]] |
| [[apelacion_medida_cuenta]] | `apelante_id` | 01 | [[apelacion_medida_cuenta.apelante_id → usuario]] |
| [[apelacion_medida_cuenta]] | `resuelta_por` | 01 | [[apelacion_medida_cuenta.resuelta_por → usuario]] |
| [[apelacion_sancion]] | `apelante_id` | ↗ 08 | [[apelacion_sancion.apelante_id → usuario]] |
| [[apelacion_sancion]] | `resuelta_por` | ↗ 08 | [[apelacion_sancion.resuelta_por → usuario]] |
| [[apelacion_sancion_org]] | `resuelta_por` | ↗ 07 | [[apelacion_sancion_org.resuelta_por → usuario]] |
| [[aprobacion_factura_proveedor]] | `aprobada_por` | ↗ 13 | [[aprobacion_factura_proveedor.aprobada_por → usuario]] |
| [[asiento_contable]] | `registrado_por` | ↗ 03 | [[asiento_contable.registrado_por → usuario]] |
| [[asiento_plantilla]] | `creada_por` | ↗ 13 | [[asiento_plantilla.creada_por → usuario]] |
| [[asignacion_rol]] | `otorgada_por` | 01 | [[asignacion_rol.otorgada_por → usuario]] |
| [[asignacion_rol]] | `usuario_id` | 01 | [[asignacion_rol.usuario_id → usuario]] |
| [[asignacion_tarifario]] | `autorizado_por` | ↗ 11 | [[asignacion_tarifario.autorizado_por → usuario]] |
| [[asignacion_tarifario]] | `usuario_id` | ↗ 11 | [[asignacion_tarifario.usuario_id → usuario]] |
| [[aviso_interno]] | `usuario_id` | ↗ 05 | [[aviso_interno.usuario_id → usuario]] |
| [[bandeja_entrada]] | `usuario_id` | ↗ 05 | [[bandeja_entrada.usuario_id → usuario]] |
| [[beneficiario_final]] | `usuario_id` | ↗ 12 | [[beneficiario_final.usuario_id → usuario]] |
| [[beneficiario_final_socio]] | `declarado_por` | ↗ 14 | [[beneficiario_final_socio.declarado_por → usuario]] |
| [[bitacora_evento]] | `actor_usuario_id` | ↗ 09 | [[bitacora_evento.actor_usuario_id → usuario]] |
| [[bitacora_evento]] | `suplantando_a_usuario_id` | ↗ 09 | [[bitacora_evento.suplantando_a_usuario_id → usuario]] |
| [[bloqueo_cuenta]] | `liberada_por` | 01 | [[bloqueo_cuenta.liberada_por → usuario]] |
| [[bloqueo_cuenta]] | `usuario_id` | 01 | [[bloqueo_cuenta.usuario_id → usuario]] |
| [[bloqueo_saldo]] | `levantada_por` | ↗ 10 | [[bloqueo_saldo.levantada_por → usuario]] |
| [[bloqueo_saldo]] | `registrado_por` | ↗ 10 | [[bloqueo_saldo.registrado_por → usuario]] |
| [[calificacion_riesgo_cliente]] | `calificado_por` | ↗ 12 | [[calificacion_riesgo_cliente.calificado_por → usuario]] |
| [[calificacion_riesgo_cliente]] | `usuario_id` | ↗ 12 | [[calificacion_riesgo_cliente.usuario_id → usuario]] |
| [[cambio_tarifario]] | `aprobado_por` | ↗ 11 | [[cambio_tarifario.aprobado_por → usuario]] |
| [[campana_promocional]] | `aprobada_por` | ↗ 11 | [[campana_promocional.aprobada_por → usuario]] |
| [[campana_publicitaria]] | `aprobada_por` | ↗ 14 | [[campana_publicitaria.aprobada_por → usuario]] |
| [[campana_push]] | `creada_por` | ↗ 05 | [[campana_push.creada_por → usuario]] |
| [[campana_push]] | `revisada_por` | ↗ 05 | [[campana_push.revisada_por → usuario]] |
| [[canal_vinculado]] | `usuario_id` | ↗ 05 | [[canal_vinculado.usuario_id → usuario]] |
| [[candidato_reemplazo]] | `usuario_id` | ↗ 08 | [[candidato_reemplazo.usuario_id → usuario]] |
| [[capacitacion_cumplimiento]] | `usuario_id` | ↗ 12 | [[capacitacion_cumplimiento.usuario_id → usuario]] |
| [[caso_investigacion_lft]] | `analista_id` | ↗ 12 | [[caso_investigacion_lft.analista_id → usuario]] |
| [[caso_investigacion_lft]] | `revisado_por` | ↗ 12 | [[caso_investigacion_lft.revisado_por → usuario]] |
| [[caso_investigacion_lft]] | `usuario_id` | ↗ 12 | [[caso_investigacion_lft.usuario_id → usuario]] |
| [[castigo_deuda]] | `aprobado_por` | ↗ 08 | [[castigo_deuda.aprobado_por → usuario]] |
| [[certificado_reputacion]] | `usuario_id` | ↗ 06 | [[certificado_reputacion.usuario_id → usuario]] |
| [[certificado_saldo]] | `solicitado_por` | ↗ 10 | [[certificado_saldo.solicitado_por → usuario]] |
| [[cierre_diario]] | `cerrado_por` | ↗ 03 | [[cierre_diario.cerrado_por → usuario]] |
| [[cierre_periodo_contable]] | `cerrado_por` | ↗ 13 | [[cierre_periodo_contable.cerrado_por → usuario]] |
| [[clic_anuncio]] | `usuario_id` | ↗ 14 | [[clic_anuncio.usuario_id → usuario]] |
| [[cobertura_incumplimiento]] | `aprobada_por` | ↗ 08 | [[cobertura_incumplimiento.aprobada_por → usuario]] |
| [[cobro_cuenta_por_cobrar]] | `registrado_por` | ↗ 13 | [[cobro_cuenta_por_cobrar.registrado_por → usuario]] |
| [[coincidencia_lista]] | `revisada_por` | ↗ 12 | [[coincidencia_lista.revisada_por → usuario]] |
| [[coincidencia_lista]] | `usuario_id` | ↗ 12 | [[coincidencia_lista.usuario_id → usuario]] |
| [[compra_a_aliado]] | `comprada_por` | ↗ 14 | [[compra_a_aliado.comprada_por → usuario]] |
| [[compra_a_aliado]] | `entregada_por` | ↗ 14 | [[compra_a_aliado.entregada_por → usuario]] |
| [[conciliacion]] | `conciliado_por` | ↗ 03 | [[conciliacion.conciliado_por → usuario]] |
| [[conciliacion_custodia]] | `ejecutada_por` | ↗ 10 | [[conciliacion_custodia.ejecutada_por → usuario]] |
| [[consentimiento]] | `usuario_id` | 01 | [[consentimiento.usuario_id → usuario]] |
| [[contrato_adhesion]] | `aprobado_por` | ↗ 12 | [[contrato_adhesion.aprobado_por → usuario]] |
| [[contrato_tercero]] | `responsable_id` | ↗ 12 | [[contrato_tercero.responsable_id → usuario]] |
| [[control_interno]] | `responsable_id` | ↗ 12 | [[control_interno.responsable_id → usuario]] |
| [[credencial_acceso]] | `usuario_id` | 01 | [[credencial_acceso.usuario_id → usuario]] |
| [[cribado_contraparte]] | `resuelto_por` | ↗ 12 | [[cribado_contraparte.resuelto_por → usuario]] |
| [[cribado_contraparte]] | `usuario_id` | ↗ 12 | [[cribado_contraparte.usuario_id → usuario]] |
| [[cuenta_bancaria_beneficiario]] | `usuario_id` | ↗ 04 | [[cuenta_bancaria_beneficiario.usuario_id → usuario]] |
| [[cuenta_billetera]] | `usuario_id` | ↗ 10 | [[cuenta_billetera.usuario_id → usuario]] |
| [[cuenta_por_cobrar_comision]] | `usuario_id` | ↗ 11 | [[cuenta_por_cobrar_comision.usuario_id → usuario]] |
| [[cuenta_servicio]] | `creada_por` | 01 | [[cuenta_servicio.creada_por → usuario]] |
| [[cuenta_servicio]] | `revocada_por` | 01 | [[cuenta_servicio.revocada_por → usuario]] |
| [[cuenta_servicio]] | `usuario_id` | 01 | [[cuenta_servicio.usuario_id → usuario]] |
| [[datos_facturacion]] | `usuario_id` | ↗ 11 | [[datos_facturacion.usuario_id → usuario]] |
| [[debida_diligencia]] | `aprobada_por` | ↗ 12 | [[debida_diligencia.aprobada_por → usuario]] |
| [[debida_diligencia]] | `segunda_revision_por` | ↗ 12 | [[debida_diligencia.segunda_revision_por → usuario]] |
| [[debida_diligencia]] | `usuario_id` | ↗ 12 | [[debida_diligencia.usuario_id → usuario]] |
| [[declaracion_origen_fondos]] | `usuario_id` | ↗ 12 | [[declaracion_origen_fondos.usuario_id → usuario]] |
| [[declaracion_origen_fondos]] | `verificada_por` | ↗ 12 | [[declaracion_origen_fondos.verificada_por → usuario]] |
| [[declaracion_pep]] | `usuario_id` | ↗ 12 | [[declaracion_pep.usuario_id → usuario]] |
| [[declaracion_pep]] | `verificada_por` | ↗ 12 | [[declaracion_pep.verificada_por → usuario]] |
| [[denuncia_resena]] | `denunciada_por` | ↗ 14 | [[denuncia_resena.denunciada_por → usuario]] |
| [[desafio_step_up]] | `usuario_id` | 01 | [[desafio_step_up.usuario_id → usuario]] |
| [[descargo_participante]] | `resuelto_por` | ↗ 08 | [[descargo_participante.resuelto_por → usuario]] |
| [[descuadre_custodia]] | `resuelto_por` | ↗ 10 | [[descuadre_custodia.resuelto_por → usuario]] |
| [[designacion_regulatoria]] | `usuario_id` | ↗ 12 | [[designacion_regulatoria.usuario_id → usuario]] |
| [[destinatario_campana]] | `usuario_id` | ↗ 05 | [[destinatario_campana.usuario_id → usuario]] |
| [[desvio_perfil]] | `usuario_id` | ↗ 12 | [[desvio_perfil.usuario_id → usuario]] |
| [[deuda_participante]] | `usuario_id` | ↗ 08 | [[deuda_participante.usuario_id → usuario]] |
| [[devengo_comision]] | `usuario_obligado_id` | ↗ 11 | [[devengo_comision.usuario_obligado_id → usuario]] |
| [[devolucion_comision]] | `autorizada_por` | ↗ 11 | [[devolucion_comision.autorizada_por → usuario]] |
| [[devolucion_comision]] | `rechazada_por` | ↗ 11 | [[devolucion_comision.rechazada_por → usuario]] |
| [[devolucion_comision]] | `solicitada_por` | ↗ 11 | [[devolucion_comision.solicitada_por → usuario]] |
| [[direccion_usuario]] | `usuario_id` | 01 | [[direccion_usuario.usuario_id → usuario]] |
| [[dispositivo]] | `usuario_id` | 01 | [[dispositivo.usuario_id → usuario]] |
| [[documento_publicado]] | `publicado_por` | ↗ 12 | [[documento_publicado.publicado_por → usuario]] |
| [[documento_socio_comercial]] | `subido_por` | ↗ 14 | [[documento_socio_comercial.subido_por → usuario]] |
| [[ejecucion_reporte]] | `solicitado_por` | ↗ 09 | [[ejecucion_reporte.solicitado_por → usuario]] |
| [[ejercicio_fiscal]] | `cerrado_por` | ↗ 13 | [[ejercicio_fiscal.cerrado_por → usuario]] |
| [[elemento_catalogo_operativo]] | `actualizado_por` | ↗ 09 | [[elemento_catalogo_operativo.actualizado_por → usuario]] |
| [[enlace_grupo]] | `emisor_id` | ↗ 02 | [[enlace_grupo.emisor_id → usuario]] |
| [[entrega_fondo]] | `autorizada_por` | ↗ 04 | [[entrega_fondo.autorizada_por → usuario]] |
| [[entrega_fondo]] | `ejecutada_por` | ↗ 04 | [[entrega_fondo.ejecutada_por → usuario]] |
| [[envio_de_correo]] | `usuario_id` | 01 | [[envio_de_correo.usuario_id → usuario]] |
| [[envio_regulatorio]] | `enviado_por` | ↗ 12 | [[envio_regulatorio.enviado_por → usuario]] |
| [[estado_cuenta_billetera]] | `solicitado_por` | ↗ 10 | [[estado_cuenta_billetera.solicitado_por → usuario]] |
| [[estado_financiero_generado]] | `generado_por` | ↗ 13 | [[estado_financiero_generado.generado_por → usuario]] |
| [[evaluacion_antifraude]] | `revisada_por` | ↗ 10 | [[evaluacion_antifraude.revisada_por → usuario]] |
| [[evaluacion_riesgo_producto]] | `aprobada_por` | ↗ 12 | [[evaluacion_riesgo_producto.aprobada_por → usuario]] |
| [[evaluacion_tercero]] | `evaluado_por` | ↗ 12 | [[evaluacion_tercero.evaluado_por → usuario]] |
| [[evento_reputacion]] | `usuario_id` | ↗ 06 | [[evento_reputacion.usuario_id → usuario]] |
| [[evento_riesgo_operativo]] | `registrado_por` | ↗ 12 | [[evento_riesgo_operativo.registrado_por → usuario]] |
| [[evento_significativo_sin]] | `registrado_por` | ↗ 11 | [[evento_significativo_sin.registrado_por → usuario]] |
| [[evidencia_incumplimiento]] | `aportada_por` | ↗ 08 | [[evidencia_incumplimiento.aportada_por → usuario]] |
| [[evidencia_medida_cuenta]] | `aportada_por` | 01 | [[evidencia_medida_cuenta.aportada_por → usuario]] |
| [[evidencia_mfa_consumida]] | `usuario_id` | ↗ 10 | [[evidencia_mfa_consumida.usuario_id → usuario]] |
| [[evidencia_step_up_consumida]] | `usuario_id` | 01 | [[evidencia_step_up_consumida.usuario_id → usuario]] |
| [[evidencia_step_up_entrega]] | `usuario_id` | ↗ 04 | [[evidencia_step_up_entrega.usuario_id → usuario]] |
| [[excepcion_conciliacion]] | `asignada_a` | ↗ 03 | [[excepcion_conciliacion.asignada_a → usuario]] |
| [[expediente_cliente]] | `responsable_id` | ↗ 12 | [[expediente_cliente.responsable_id → usuario]] |
| [[expediente_cliente]] | `usuario_id` | ↗ 12 | [[expediente_cliente.usuario_id → usuario]] |
| [[expediente_kyb_socio]] | `abierto_por` | ↗ 14 | [[expediente_kyb_socio.abierto_por → usuario]] |
| [[expediente_kyb_socio]] | `resuelto_por` | ↗ 14 | [[expediente_kyb_socio.resuelto_por → usuario]] |
| [[expediente_medida_cuenta]] | `decidida_por` | 01 | [[expediente_medida_cuenta.decidida_por → usuario]] |
| [[expediente_medida_cuenta]] | `entrega_liberada_por` | 01 | [[expediente_medida_cuenta.entrega_liberada_por → usuario]] |
| [[expediente_medida_cuenta]] | `propuesta_por` | 01 | [[expediente_medida_cuenta.propuesta_por → usuario]] |
| [[expediente_medida_cuenta]] | `usuario_id` | 01 | [[expediente_medida_cuenta.usuario_id → usuario]] |
| [[extracto_bancario]] | `importado_por` | ↗ 03 | [[extracto_bancario.importado_por → usuario]] |
| [[factor_mfa]] | `usuario_id` | 01 | [[factor_mfa.usuario_id → usuario]] |
| [[factor_riesgo_evaluado]] | `usuario_id` | ↗ 12 | [[factor_riesgo_evaluado.usuario_id → usuario]] |
| [[factura_electronica]] | `usuario_id` | ↗ 11 | [[factura_electronica.usuario_id → usuario]] |
| [[factura_proveedor]] | `aprobada_por` | ↗ 13 | [[factura_proveedor.aprobada_por → usuario]] |
| [[factura_proveedor]] | `registrada_por` | ↗ 13 | [[factura_proveedor.registrada_por → usuario]] |
| [[fondeo_entrega]] | `fondeada_por` | ↗ 04 | [[fondeo_entrega.fondeada_por → usuario]] |
| [[gestion_cobranza]] | `gestor_asignado_id` | ↗ 08 | [[gestion_cobranza.gestor_asignado_id → usuario]] |
| [[hallazgo_auditoria]] | `responsable_id` | ↗ 12 | [[hallazgo_auditoria.responsable_id → usuario]] |
| [[historial_credencial]] | `usuario_id` | 01 | [[historial_credencial.usuario_id → usuario]] |
| [[historial_estado_entrega]] | `ejecutado_por` | ↗ 04 | [[historial_estado_entrega.ejecutado_por → usuario]] |
| [[historial_estado_grupo]] | `ejecutado_por` | ↗ 02 | [[historial_estado_grupo.ejecutado_por → usuario]] |
| [[historial_estado_incumplimiento]] | `ejecutado_por` | ↗ 08 | [[historial_estado_incumplimiento.ejecutado_por → usuario]] |
| [[historial_estado_medida_cuenta]] | `ejecutado_por` | 01 | [[historial_estado_medida_cuenta.ejecutado_por → usuario]] |
| [[historial_estado_reembolso]] | `ejecutado_por` | ↗ 03 | [[historial_estado_reembolso.ejecutado_por → usuario]] |
| [[historial_incumplimiento_usuario]] | `usuario_id` | ↗ 08 | [[historial_incumplimiento_usuario.usuario_id → usuario]] |
| [[importacion_catalogo]] | `cargada_por` | ↗ 14 | [[importacion_catalogo.cargada_por → usuario]] |
| [[importacion_catalogo]] | `confirmada_por` | ↗ 14 | [[importacion_catalogo.confirmada_por → usuario]] |
| [[impresion_anuncio]] | `usuario_id` | ↗ 14 | [[impresion_anuncio.usuario_id → usuario]] |
| [[incidencia_entrega]] | `asignada_a` | ↗ 04 | [[incidencia_entrega.asignada_a → usuario]] |
| [[incidencia_entrega]] | `reportada_por` | ↗ 04 | [[incidencia_entrega.reportada_por → usuario]] |
| [[incidente_seguridad]] | `responsable_id` | ↗ 12 | [[incidente_seguridad.responsable_id → usuario]] |
| [[insignia_otorgada]] | `usuario_id` | ↗ 06 | [[insignia_otorgada.usuario_id → usuario]] |
| [[instrumento_fondeo]] | `usuario_id` | ↗ 10 | [[instrumento_fondeo.usuario_id → usuario]] |
| [[intento_autenticacion]] | `usuario_id` | 01 | [[intento_autenticacion.usuario_id → usuario]] |
| [[invitacion]] | `emisor_id` | ↗ 02 | [[invitacion.emisor_id → usuario]] |
| [[licencia_regulatoria]] | `responsable_id` | ↗ 12 | [[licencia_regulatoria.responsable_id → usuario]] |
| [[liquidacion_ingresos]] | `cerrada_por` | ↗ 11 | [[liquidacion_ingresos.cerrada_por → usuario]] |
| [[lista_restriccion_interna]] | `retirado_por` | ↗ 08 | [[lista_restriccion_interna.retirado_por → usuario]] |
| [[lista_restriccion_interna]] | `usuario_id` | ↗ 08 | [[lista_restriccion_interna.usuario_id → usuario]] |
| [[matriz_riesgo_lft]] | `aprobada_por` | ↗ 12 | [[matriz_riesgo_lft.aprobada_por → usuario]] |
| [[movimiento_fondo]] | `registrado_por` | ↗ 08 | [[movimiento_fondo.registrado_por → usuario]] |
| [[notificacion]] | `usuario_id` | ↗ 05 | [[notificacion.usuario_id → usuario]] |
| [[observacion_regulatoria]] | `responsable_id` | ↗ 12 | [[observacion_regulatoria.responsable_id → usuario]] |
| [[oficial_cumplimiento]] | `usuario_id` | ↗ 12 | [[oficial_cumplimiento.usuario_id → usuario]] |
| [[orden_compra]] | `aprobada_por` | ↗ 13 | [[orden_compra.aprobada_por → usuario]] |
| [[orden_compra]] | `creada_por` | ↗ 13 | [[orden_compra.creada_por → usuario]] |
| [[orden_retiro]] | `aprobada_por` | ↗ 10 | [[orden_retiro.aprobada_por → usuario]] |
| [[orden_retiro]] | `solicitada_por` | ↗ 10 | [[orden_retiro.solicitada_por → usuario]] |
| [[organizador]] | `usuario_id` | ↗ 07 | [[organizador.usuario_id → usuario]] |
| [[pago]] | `registrado_por` | ↗ 03 | [[pago.registrado_por → usuario]] |
| [[pago_a_proveedor]] | `autorizado_por` | ↗ 13 | [[pago_a_proveedor.autorizado_por → usuario]] |
| [[paquete_asignado_socio]] | `asignado_por` | ↗ 14 | [[paquete_asignado_socio.asignado_por → usuario]] |
| [[paquete_socio]] | `actualizado_por` | ↗ 14 | [[paquete_socio.actualizado_por → usuario]] |
| [[paquete_socio]] | `creado_por` | ↗ 14 | [[paquete_socio.creado_por → usuario]] |
| [[participante]] | `usuario_id` | ↗ 02 | [[participante.usuario_id → usuario]] |
| [[partida_presupuestaria]] | `agregada_por` | ↗ 13 | [[partida_presupuestaria.agregada_por → usuario]] |
| [[pedido_refondeo]] | `pedido_por` | ↗ 04 | [[pedido_refondeo.pedido_por → usuario]] |
| [[perfil_financiero]] | `usuario_id` | 01 | [[perfil_financiero.usuario_id → usuario]] |
| [[perfil_transaccional]] | `usuario_id` | ↗ 12 | [[perfil_transaccional.usuario_id → usuario]] |
| [[permiso_marketing]] | `usuario_id` | ↗ 05 | [[permiso_marketing.usuario_id → usuario]] |
| [[permiso_usuario_socio]] | `otorgado_por` | ↗ 14 | [[permiso_usuario_socio.otorgado_por → usuario]] |
| [[permiso_usuario_socio]] | `revocado_por` | ↗ 14 | [[permiso_usuario_socio.revocado_por → usuario]] |
| [[plan_accion_riesgo]] | `responsable_id` | ↗ 12 | [[plan_accion_riesgo.responsable_id → usuario]] |
| [[plan_continuidad]] | `responsable_id` | ↗ 12 | [[plan_continuidad.responsable_id → usuario]] |
| [[plan_regularizacion]] | `aprobado_por` | ↗ 03 | [[plan_regularizacion.aprobado_por → usuario]] |
| [[politica_billetera]] | `aprobada_por` | ↗ 10 | [[politica_billetera.aprobada_por → usuario]] |
| [[politica_interna]] | `responsable_id` | ↗ 12 | [[politica_interna.responsable_id → usuario]] |
| [[politica_marketing]] | `aprobada_por` | ↗ 05 | [[politica_marketing.aprobada_por → usuario]] |
| [[politica_marketing]] | `definida_por` | ↗ 05 | [[politica_marketing.definida_por → usuario]] |
| [[politica_medida_cuenta]] | `aprobada_por` | 01 | [[politica_medida_cuenta.aprobada_por → usuario]] |
| [[postulacion_emparejamiento]] | `usuario_id` | ↗ 02 | [[postulacion_emparejamiento.usuario_id → usuario]] |
| [[preferencia_notificacion]] | `usuario_id` | 01 | [[preferencia_notificacion.usuario_id → usuario]] |
| [[presupuesto]] | `aprobado_por` | ↗ 13 | [[presupuesto.aprobado_por → usuario]] |
| [[presupuesto]] | `creado_por` | ↗ 13 | [[presupuesto.creado_por → usuario]] |
| [[proceso_anonimizacion]] | `usuario_id` | ↗ 09 | [[proceso_anonimizacion.usuario_id → usuario]] |
| [[progreso_tutorial]] | `usuario_id` | 01 | [[progreso_tutorial.usuario_id → usuario]] |
| [[promesa_pago]] | `registrada_por` | ↗ 08 | [[promesa_pago.registrada_por → usuario]] |
| [[propuesta_politica_marketing]] | `propuesta_por` | ↗ 05 | [[propuesta_politica_marketing.propuesta_por → usuario]] |
| [[propuesta_politica_marketing]] | `revisada_por` | ↗ 05 | [[propuesta_politica_marketing.revisada_por → usuario]] |
| [[prueba_continuidad]] | `ejecutada_por` | ↗ 12 | [[prueba_continuidad.ejecutada_por → usuario]] |
| [[prueba_control]] | `ejecutada_por` | ↗ 12 | [[prueba_control.ejecutada_por → usuario]] |
| [[publicacion_guardada]] | `usuario_id` | ↗ 14 | [[publicacion_guardada.usuario_id → usuario]] |
| [[puntaje_reputacion]] | `usuario_id` | ↗ 06 | [[puntaje_reputacion.usuario_id → usuario]] |
| [[punto_reclamo]] | `responsable_id` | ↗ 12 | [[punto_reclamo.responsable_id → usuario]] |
| [[reclamo_cliente]] | `responsable_id` | ↗ 12 | [[reclamo_cliente.responsable_id → usuario]] |
| [[reclamo_cliente]] | `usuario_id` | ↗ 12 | [[reclamo_cliente.usuario_id → usuario]] |
| [[reconfirmacion_de_autor]] | `reconfirmada_por` | ↗ 13 | [[reconfirmacion_de_autor.reconfirmada_por → usuario]] |
| [[reembolso]] | `aprobado_por` | ↗ 03 | [[reembolso.aprobado_por → usuario]] |
| [[reembolso]] | `solicitado_por` | ↗ 03 | [[reembolso.solicitado_por → usuario]] |
| [[referencia_personal]] | `usuario_id` | 01 | [[referencia_personal.usuario_id → usuario]] |
| [[registro_acceso_datos]] | `usuario_afectado_id` | ↗ 09 | [[registro_acceso_datos.usuario_afectado_id → usuario]] |
| [[registro_acceso_datos]] | `usuario_consultor_id` | ↗ 09 | [[registro_acceso_datos.usuario_consultor_id → usuario]] |
| [[registro_incumplimiento]] | `reportado_por` | ↗ 08 | [[registro_incumplimiento.reportado_por → usuario]] |
| [[registro_incumplimiento]] | `responsable_gestion` | ↗ 08 | [[registro_incumplimiento.responsable_gestion → usuario]] |
| [[registro_incumplimiento]] | `usuario_id` | ↗ 08 | [[registro_incumplimiento.usuario_id → usuario]] |
| [[registro_operacion_relevante]] | `usuario_id` | ↗ 12 | [[registro_operacion_relevante.usuario_id → usuario]] |
| [[regla_antifraude]] | `aprobada_por` | ↗ 10 | [[regla_antifraude.aprobada_por → usuario]] |
| [[regla_monitoreo_lft]] | `aprobada_por` | ↗ 12 | [[regla_monitoreo_lft.aprobada_por → usuario]] |
| [[reglamento_grupo]] | `redactado_por` | ↗ 02 | [[reglamento_grupo.redactado_por → usuario]] |
| [[reporte_operacion_sospechosa]] | `aprobado_por` | ↗ 12 | [[reporte_operacion_sospechosa.aprobado_por → usuario]] |
| [[reporte_operacion_sospechosa]] | `usuario_id` | ↗ 12 | [[reporte_operacion_sospechosa.usuario_id → usuario]] |
| [[reporte_regulatorio]] | `aprobado_por` | ↗ 12 | [[reporte_regulatorio.aprobado_por → usuario]] |
| [[reporte_regulatorio]] | `generado_por` | ↗ 12 | [[reporte_regulatorio.generado_por → usuario]] |
| [[reporte_regulatorio]] | `revisado_por` | ↗ 12 | [[reporte_regulatorio.revisado_por → usuario]] |
| [[representante_legal_anterior]] | `representante_id` | ↗ 14 | [[representante_legal_anterior.representante_id → usuario]] |
| [[representante_socio_comercial]] | `registrado_por` | ↗ 14 | [[representante_socio_comercial.registrado_por → usuario]] |
| [[representante_socio_comercial]] | `usuario_id` | ↗ 14 | [[representante_socio_comercial.usuario_id → usuario]] |
| [[reputacion_usuario]] | `usuario_id` | 01 | [[reputacion_usuario.usuario_id → usuario]] |
| [[requerimiento_autoridad]] | `preparada_por` | ↗ 12 | [[requerimiento_autoridad.preparada_por → usuario]] |
| [[requerimiento_autoridad]] | `registrado_por` | ↗ 12 | [[requerimiento_autoridad.registrado_por → usuario]] |
| [[requerimiento_autoridad]] | `respondido_por` | ↗ 12 | [[requerimiento_autoridad.respondido_por → usuario]] |
| [[requerimiento_autoridad]] | `usuario_afectado_id` | ↗ 12 | [[requerimiento_autoridad.usuario_afectado_id → usuario]] |
| [[resena_compra]] | `escrita_por` | ↗ 14 | [[resena_compra.escrita_por → usuario]] |
| [[resena_compra]] | `respondida_por` | ↗ 14 | [[resena_compra.respondida_por → usuario]] |
| [[resena_participante]] | `evaluado_usuario_id` | ↗ 06 | [[resena_participante.evaluado_usuario_id → usuario]] |
| [[resena_participante]] | `moderada_por` | ↗ 06 | [[resena_participante.moderada_por → usuario]] |
| [[resolucion_de_anulacion]] | `resuelta_por` | ↗ 13 | [[resolucion_de_anulacion.resuelta_por → usuario]] |
| [[respuesta_idempotente]] | `usuario_id` | ↗ 10 | [[respuesta_idempotente.usuario_id → usuario]] |
| [[restriccion_usuario]] | `levantada_por` | 01 | [[restriccion_usuario.levantada_por → usuario]] |
| [[restriccion_usuario]] | `usuario_id` | 01 | [[restriccion_usuario.usuario_id → usuario]] |
| [[retencion_saldo]] | `liberada_por` | ↗ 10 | [[retencion_saldo.liberada_por → usuario]] |
| [[reverso_transaccion]] | `autorizada_por` | ↗ 10 | [[reverso_transaccion.autorizada_por → usuario]] |
| [[revision_creativa]] | `revisada_por` | ↗ 14 | [[revision_creativa.revisada_por → usuario]] |
| [[revision_periodica_kyc]] | `ejecutada_por` | ↗ 12 | [[revision_periodica_kyc.ejecutada_por → usuario]] |
| [[revision_periodica_kyc]] | `usuario_id` | ↗ 12 | [[revision_periodica_kyc.usuario_id → usuario]] |
| [[rol]] | `creado_por` | 01 | [[rol.creado_por → usuario]] |
| [[sancion]] | `aplicada_por` | ↗ 08 | [[sancion.aplicada_por → usuario]] |
| [[sancion]] | `usuario_id` | ↗ 08 | [[sancion.usuario_id → usuario]] |
| [[sancion_organizador]] | `aplicada_por` | ↗ 07 | [[sancion_organizador.aplicada_por → usuario]] |
| [[score_riesgo_incumplimiento]] | `usuario_id` | ↗ 08 | [[score_riesgo_incumplimiento.usuario_id → usuario]] |
| [[segmento_audiencia]] | `creado_por` | ↗ 14 | [[segmento_audiencia.creado_por → usuario]] |
| [[sesion]] | `usuario_id` | 01 | [[sesion.usuario_id → usuario]] |
| [[simulacion_tarifa]] | `ejecutada_por` | ↗ 11 | [[simulacion_tarifa.ejecutada_por → usuario]] |
| [[snapshot_reputacion]] | `usuario_id` | ↗ 06 | [[snapshot_reputacion.usuario_id → usuario]] |
| [[socio_comercial]] | `representante_legal_id` | ↗ 14 | [[socio_comercial.representante_legal_id → usuario]] |
| [[socio_comercial]] | `verificado_por` | ↗ 14 | [[socio_comercial.verificado_por → usuario]] |
| [[solicitud_baja]] | `usuario_id` | 01 | [[solicitud_baja.usuario_id → usuario]] |
| [[solicitud_cambio_rol]] | `propuesta_por` | 01 | [[solicitud_cambio_rol.propuesta_por → usuario]] |
| [[solicitud_cambio_rol]] | `resuelta_por` | 01 | [[solicitud_cambio_rol.resuelta_por → usuario]] |
| [[solicitud_cierre_billetera]] | `aprobada_por` | ↗ 10 | [[solicitud_cierre_billetera.aprobada_por → usuario]] |
| [[solicitud_datos_personales]] | `atendida_por` | ↗ 09 | [[solicitud_datos_personales.atendida_por → usuario]] |
| [[solicitud_datos_personales]] | `usuario_id` | ↗ 09 | [[solicitud_datos_personales.usuario_id → usuario]] |
| [[solicitud_ingreso]] | `revisada_por` | ↗ 02 | [[solicitud_ingreso.revisada_por → usuario]] |
| [[solicitud_ingreso]] | `usuario_id` | ↗ 02 | [[solicitud_ingreso.usuario_id → usuario]] |
| [[solicitud_recuperacion_acceso]] | `decidida_por` | 01 | [[solicitud_recuperacion_acceso.decidida_por → usuario]] |
| [[solicitud_recuperacion_acceso]] | `solicitada_por` | 01 | [[solicitud_recuperacion_acceso.solicitada_por → usuario]] |
| [[solicitud_recuperacion_acceso]] | `usuario_id` | 01 | [[solicitud_recuperacion_acceso.usuario_id → usuario]] |
| [[solicitud_reverso]] | `autorizada_por` | ↗ 10 | [[solicitud_reverso.autorizada_por → usuario]] |
| [[solicitud_reverso]] | `rechazada_por` | ↗ 10 | [[solicitud_reverso.rechazada_por → usuario]] |
| [[solicitud_reverso]] | `solicitada_por` | ↗ 10 | [[solicitud_reverso.solicitada_por → usuario]] |
| [[sorteo_turnos]] | `ejecutado_por` | ↗ 02 | [[sorteo_turnos.ejecutado_por → usuario]] |
| [[sucursal_usuario_socio]] | `otorgado_por` | ↗ 14 | [[sucursal_usuario_socio.otorgado_por → usuario]] |
| [[sucursal_usuario_socio]] | `revocado_por` | ↗ 14 | [[sucursal_usuario_socio.revocado_por → usuario]] |
| [[sugerencia_socio]] | `sugerida_por` | ↗ 14 | [[sugerencia_socio.sugerida_por → usuario]] |
| [[tarifario]] | `aprobado_por` | ↗ 11 | [[tarifario.aprobado_por → usuario]] |
| [[tercero_comercial]] | `creado_por` | ↗ 13 | [[tercero_comercial.creado_por → usuario]] |
| [[ticket_soporte]] | `asignado_a` | ↗ 09 | [[ticket_soporte.asignado_a → usuario]] |
| [[ticket_soporte]] | `usuario_id` | ↗ 09 | [[ticket_soporte.usuario_id → usuario]] |
| [[token_verificacion]] | `usuario_id` | 01 | [[token_verificacion.usuario_id → usuario]] |
| [[tope_de_consulta]] | `usuario_id` | 01 | [[tope_de_consulta.usuario_id → usuario]] |
| [[transaccion_billetera]] | `iniciada_por` | ↗ 10 | [[transaccion_billetera.iniciada_por → usuario]] |
| [[usuario_interno]] | `usuario_id` | 01 | [[usuario_interno.usuario_id → usuario]] |
| [[validacion_pre_entrega]] | `omitida_por` | ↗ 04 | [[validacion_pre_entrega.omitida_por → usuario]] |
| [[verificacion_cuenta_destino]] | `verificada_por` | ↗ 04 | [[verificacion_cuenta_destino.verificada_por → usuario]] |

## Entidades vecinas

[[abono_recuperacion]] · [[acceso_de_persona]] · [[accion_cobranza]] · [[aceptacion_contrato]] · [[acta_comite]] · [[activo_informacion]] · [[actuacion_expediente_kyb]] · [[acuerdo]] · [[acuerdo_quita]] · [[alerta_cumplimiento]] · [[alerta_monitoreo_lft]] · [[alerta_temprana]] · [[anulacion_de_documento]] · [[apelacion_medida_cuenta]] · [[apelacion_sancion]] · [[apelacion_sancion_org]] · [[aprobacion_factura_proveedor]] · [[asiento_contable]] · [[asiento_plantilla]] · [[asignacion_rol]] · [[asignacion_tarifario]] · [[aviso_interno]] · [[bandeja_entrada]] · [[beneficiario_final]] · [[beneficiario_final_socio]] · [[bitacora_evento]] · [[bloqueo_cuenta]] · [[bloqueo_saldo]] · [[calificacion_riesgo_cliente]] · [[cambio_tarifario]] · [[campana_promocional]] · [[campana_publicitaria]] · [[campana_push]] · [[canal_vinculado]] · [[candidato_reemplazo]] · [[capacitacion_cumplimiento]] · [[caso_investigacion_lft]] · [[castigo_deuda]] · [[certificado_reputacion]] · [[certificado_saldo]] · [[cierre_diario]] · [[cierre_periodo_contable]] · [[clic_anuncio]] · [[cobertura_incumplimiento]] · [[cobro_cuenta_por_cobrar]] · [[coincidencia_lista]] · [[compra_a_aliado]] · [[conciliacion]] · [[conciliacion_custodia]] · [[consentimiento]] · [[contrato_adhesion]] · [[contrato_tercero]] · [[control_interno]] · [[credencial_acceso]] · [[cribado_contraparte]] · [[cuenta_bancaria_beneficiario]] · [[cuenta_billetera]] · [[cuenta_por_cobrar_comision]] · [[cuenta_servicio]] · [[datos_facturacion]] · [[debida_diligencia]] · [[declaracion_origen_fondos]] · [[declaracion_pep]] · [[denuncia_resena]] · [[desafio_step_up]] · [[descargo_participante]] · [[descuadre_custodia]] · [[designacion_regulatoria]] · [[destinatario_campana]] · [[desvio_perfil]] · [[deuda_participante]] · [[devengo_comision]] · [[devolucion_comision]] · [[direccion_usuario]] · [[dispositivo]] · [[documento_publicado]] · [[documento_socio_comercial]] · [[ejecucion_reporte]] · [[ejercicio_fiscal]] · [[elemento_catalogo_operativo]] · [[enlace_grupo]] · [[entrega_fondo]] · [[envio_de_correo]] · [[envio_regulatorio]] · [[estado_cuenta_billetera]] · [[estado_financiero_generado]] · [[evaluacion_antifraude]] · [[evaluacion_riesgo_producto]] · [[evaluacion_tercero]] · [[evento_reputacion]] · [[evento_riesgo_operativo]] · [[evento_significativo_sin]] · [[evidencia_incumplimiento]] · [[evidencia_medida_cuenta]] · [[evidencia_mfa_consumida]] · [[evidencia_step_up_consumida]] · [[evidencia_step_up_entrega]] · [[excepcion_conciliacion]] · [[expediente_cliente]] · [[expediente_kyb_socio]] · [[expediente_medida_cuenta]] · [[extracto_bancario]] · [[factor_mfa]] · [[factor_riesgo_evaluado]] · [[factura_electronica]] · [[factura_proveedor]] · [[fondeo_entrega]] · [[gestion_cobranza]] · [[hallazgo_auditoria]] · [[historial_credencial]] · [[historial_estado_entrega]] · [[historial_estado_grupo]] · [[historial_estado_incumplimiento]] · [[historial_estado_medida_cuenta]] · [[historial_estado_reembolso]] · [[historial_incumplimiento_usuario]] · [[importacion_catalogo]] · [[impresion_anuncio]] · [[incidencia_entrega]] · [[incidente_seguridad]] · [[insignia_otorgada]] · [[instrumento_fondeo]] · [[intento_autenticacion]] · [[invitacion]] · [[licencia_regulatoria]] · [[liquidacion_ingresos]] · [[lista_restriccion_interna]] · [[matriz_riesgo_lft]] · [[movimiento_fondo]] · [[notificacion]] · [[observacion_regulatoria]] · [[oficial_cumplimiento]] · [[orden_compra]] · [[orden_retiro]] · [[organizador]] · [[pago]] · [[pago_a_proveedor]] · [[paquete_asignado_socio]] · [[paquete_socio]] · [[participante]] · [[partida_presupuestaria]] · [[pedido_refondeo]] · [[perfil_financiero]] · [[perfil_transaccional]] · [[permiso_marketing]] · [[permiso_usuario_socio]] · [[plan_accion_riesgo]] · [[plan_continuidad]] · [[plan_regularizacion]] · [[politica_billetera]] · [[politica_interna]] · [[politica_marketing]] · [[politica_medida_cuenta]] · [[postulacion_emparejamiento]] · [[preferencia_notificacion]] · [[presupuesto]] · [[proceso_anonimizacion]] · [[progreso_tutorial]] · [[promesa_pago]] · [[propuesta_politica_marketing]] · [[prueba_continuidad]] · [[prueba_control]] · [[publicacion_guardada]] · [[puntaje_reputacion]] · [[punto_reclamo]] · [[reclamo_cliente]] · [[reconfirmacion_de_autor]] · [[reembolso]] · [[referencia_personal]] · [[registro_acceso_datos]] · [[registro_incumplimiento]] · [[registro_operacion_relevante]] · [[regla_antifraude]] · [[regla_monitoreo_lft]] · [[reglamento_grupo]] · [[reporte_operacion_sospechosa]] · [[reporte_regulatorio]] · [[representante_legal_anterior]] · [[representante_socio_comercial]] · [[reputacion_usuario]] · [[requerimiento_autoridad]] · [[resena_compra]] · [[resena_participante]] · [[resolucion_de_anulacion]] · [[respuesta_idempotente]] · [[restriccion_usuario]] · [[retencion_saldo]] · [[reverso_transaccion]] · [[revision_creativa]] · [[revision_periodica_kyc]] · [[rol]] · [[sancion]] · [[sancion_organizador]] · [[score_riesgo_incumplimiento]] · [[segmento_audiencia]] · [[sesion]] · [[simulacion_tarifa]] · [[snapshot_reputacion]] · [[socio_comercial]] · [[solicitud_baja]] · [[solicitud_cambio_rol]] · [[solicitud_cierre_billetera]] · [[solicitud_datos_personales]] · [[solicitud_ingreso]] · [[solicitud_recuperacion_acceso]] · [[solicitud_reverso]] · [[sorteo_turnos]] · [[sucursal_usuario_socio]] · [[sugerencia_socio]] · [[tarifario]] · [[tercero_comercial]] · [[ticket_soporte]] · [[token_verificacion]] · [[tope_de_consulta]] · [[transaccion_billetera]] · [[usuario_interno]] · [[validacion_pre_entrega]] · [[verificacion_cuenta_destino]]

## Ver también

- Justificación de negocio: [[01_identidad_usuarios]]
- Diagramas: `docs/entidades/01_identidad_usuarios.puml`
- Índice: [[_Entidades]] · [[Index]]
