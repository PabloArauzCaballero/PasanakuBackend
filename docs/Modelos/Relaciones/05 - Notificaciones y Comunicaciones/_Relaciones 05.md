---
tags:
  - moc
  - modulo/05-notificaciones-y-comunicaciones
modulo: "05 — Notificaciones y Comunicaciones"
relaciones_fk: 34
---

# 05 — Notificaciones y Comunicaciones · relaciones

Las **34 claves foráneas** que salen de las tablas de este módulo.

[[_Relaciones|← Todas las relaciones]] · [[Index]]

| Relación | Destino | Cruza | Opcional |
| --- | --- | :-: | :-: |
| [[aviso_interno.usuario_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[bandeja_entrada.notificacion_id → notificacion]] | [[notificacion]] | — | no |
| [[bandeja_entrada.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[cambio_proveedor.proveedor_id → proveedor_mensajeria]] | [[proveedor_mensajeria]] | — | no |
| [[campana_push.creada_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[campana_push.revisada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[canal_vinculado.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[cola_envio.envio_id → envio_notificacion]] | [[envio_notificacion]] | — | no |
| [[cola_muerta.envio_id → envio_notificacion]] | [[envio_notificacion]] | — | no |
| [[destinatario_campana.campana_id → campana_promocional]] | [[campana_promocional]] | ↗ 11 | no |
| [[destinatario_campana.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[enlace_pago_notificado.notificacion_id → notificacion]] | [[notificacion]] | — | no |
| [[enlace_pago_notificado.orden_cobro_id → orden_cobro]] | [[orden_cobro]] | ↗ 03 | no |
| [[enlace_pago_notificado.token_id → token_verificacion]] | [[token_verificacion]] | ↗ 01 | no |
| [[envio_notificacion.canal_vinculado_id → canal_vinculado]] | [[canal_vinculado]] | — | sí |
| [[envio_notificacion.notificacion_id → notificacion]] | [[notificacion]] | — | no |
| [[envio_notificacion.proveedor_id → proveedor_mensajeria]] | [[proveedor_mensajeria]] | — | no |
| [[envio_notificacion.version_plantilla_id → version_plantilla]] | [[version_plantilla]] | — | no |
| [[evento_entrega_mensaje.envio_id → envio_notificacion]] | [[envio_notificacion]] | — | no |
| [[evidencia_step_up_mensajeria.cambio_id → None]] | [[None]] | — | no |
| [[notificacion.evento_id → evento_notificable]] | [[evento_notificable]] | — | no |
| [[notificacion.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[permiso_marketing.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[plantilla_mensaje.evento_id → evento_notificable]] | [[evento_notificable]] | — | no |
| [[politica_marketing.aprobada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[politica_marketing.definida_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[politica_marketing.propuesta_id → propuesta_grupo]] | [[propuesta_grupo]] | ↗ 02 | sí |
| [[programacion_recordatorio.evento_id → evento_notificable]] | [[evento_notificable]] | — | no |
| [[programacion_recordatorio.grupo_id → grupo]] | [[grupo]] | ↗ 02 | sí |
| [[propuesta_politica_marketing.propuesta_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[propuesta_politica_marketing.revisada_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[respuesta_entrante.canal_vinculado_id → canal_vinculado]] | [[canal_vinculado]] | — | no |
| [[respuesta_entrante.notificacion_relacionada_id → notificacion]] | [[notificacion]] | — | sí |
| [[version_plantilla.plantilla_id → plantilla_mensaje]] | [[plantilla_mensaje]] | — | no |
