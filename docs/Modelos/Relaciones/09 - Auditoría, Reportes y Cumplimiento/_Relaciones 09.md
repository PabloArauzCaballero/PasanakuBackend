---
tags:
  - moc
  - modulo/09-auditoria-reportes-y-cumplimiento
modulo: "09 — Auditoría, Reportes y Cumplimiento"
relaciones_fk: 24
---

# 09 — Auditoría, Reportes y Cumplimiento · relaciones

Las **24 claves foráneas** que salen de las tablas de este módulo.

[[_Relaciones|← Todas las relaciones]] · [[Index]]

| Relación | Destino | Cruza | Opcional |
| --- | --- | :-: | :-: |
| [[area_de_tablero.tablero_id → tablero]] | [[tablero]] | — | no |
| [[bitacora_evento.actor_usuario_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[bitacora_evento.grupo_id → grupo]] | [[grupo]] | ↗ 02 | sí |
| [[bitacora_evento.suplantando_a_usuario_id → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[ejecucion_reporte.definicion_id → definicion_reporte]] | [[definicion_reporte]] | — | no |
| [[ejecucion_reporte.grupo_id → grupo]] | [[grupo]] | ↗ 02 | sí |
| [[ejecucion_reporte.solicitado_por → usuario]] | [[usuario]] | ↗ 01 | no |
| [[elemento_catalogo_operativo.actualizado_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[elemento_catalogo_operativo.catalogo_operativo_id → catalogo_operativo]] | [[catalogo_operativo]] | — | no |
| [[exportacion_reporte.ejecucion_id → ejecucion_reporte]] | [[ejecucion_reporte]] | — | no |
| [[ficha_gobierno_tabla.politica_retencion_id → politica_retencion]] | [[politica_retencion]] | — | sí |
| [[indicador_kpi.definicion_indicador_id → definicion_indicador]] | [[definicion_indicador]] | — | no |
| [[indicador_publicado.definicion_indicador_id → definicion_indicador]] | [[definicion_indicador]] | — | no |
| [[proceso_anonimizacion.solicitud_id → solicitud_datos_personales]] | [[solicitud_datos_personales]] | — | sí |
| [[proceso_anonimizacion.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[programacion_reporte.definicion_id → definicion_reporte]] | [[definicion_reporte]] | — | no |
| [[registro_acceso_datos.usuario_afectado_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[registro_acceso_datos.usuario_consultor_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[sesion_error_cliente.grupo_error_cliente_id → grupo_error_cliente]] | [[grupo_error_cliente]] | — | no |
| [[solicitud_datos_personales.atendida_por → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[solicitud_datos_personales.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
| [[tarjeta_de_tablero.tablero_id → tablero]] | [[tablero]] | — | no |
| [[ticket_soporte.asignado_a → usuario]] | [[usuario]] | ↗ 01 | sí |
| [[ticket_soporte.usuario_id → usuario]] | [[usuario]] | ↗ 01 | no |
