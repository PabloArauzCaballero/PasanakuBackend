---
tags:
  - moc
  - modulo/01-identidad-usuarios-y-seguridad
modulo: "01 — Identidad, Usuarios y Seguridad"
entidades: 39
---

# 01 — Identidad, Usuarios y Seguridad · entidades

Las **39 tablas** de este módulo. Justificación de negocio en [[01_identidad_usuarios]].

[[_Entidades|← Todas las entidades]] · [[Index]]

| Tabla | Columnas | FK sal. | FK ent. |
| --- | --: | --: | --: |
| [[usuario]] | 18 | 0 | 287 |
| [[direccion_usuario]] | 8 | 1 | 0 |
| [[perfil_financiero]] | 8 | 1 | 0 |
| [[credencial_acceso]] | 8 | 1 | 0 |
| [[historial_credencial]] | 4 | 1 | 0 |
| [[politica_token]] | 12 | 0 | 0 |
| [[token_verificacion]] | 31 | 4 | 10 |
| [[intento_validacion_token]] | 7 | 1 | 0 |
| [[factor_mfa]] | 9 | 1 | 0 |
| [[dispositivo]] | 11 | 1 | 4 |
| [[sesion]] | 11 | 2 | 1 |
| [[intento_autenticacion]] | 10 | 1 | 0 |
| [[bloqueo_cuenta]] | 7 | 2 | 0 |
| [[restriccion_usuario]] | 10 | 2 | 0 |
| [[alcance_invitacion]] | 10 | 1 | 0 |
| [[referencia_personal]] | 7 | 1 | 0 |
| [[rol]] | 10 | 1 | 4 |
| [[solicitud_cambio_rol]] | 11 | 3 | 0 |
| [[cuenta_servicio]] | 12 | 4 | 0 |
| [[permiso]] | 8 | 0 | 1 |
| [[par_incompatible]] | 4 | 2 | 0 |
| [[usuario_interno]] | 7 | 1 | 0 |
| [[rol_permiso]] | 3 | 2 | 0 |
| [[asignacion_rol]] | 10 | 3 | 0 |
| [[consentimiento]] | 11 | 1 | 0 |
| [[preferencia_notificacion]] | 12 | 1 | 0 |
| [[reputacion_usuario]] | 11 | 1 | 0 |
| [[solicitud_baja]] | 6 | 1 | 0 |
| [[progreso_tutorial]] | 11 | 1 | 0 |
| [[politica_medida_cuenta]] | 10 | 1 | 1 |
| [[expediente_medida_cuenta]] | 27 | 5 | 3 |
| [[evidencia_medida_cuenta]] | 7 | 2 | 0 |
| [[historial_estado_medida_cuenta]] | 7 | 2 | 0 |
| [[apelacion_medida_cuenta]] | 10 | 3 | 0 |
| [[evidencia_step_up_consumida]] | 6 | 1 | 0 |
| [[desafio_step_up]] | 13 | 1 | 0 |
| [[tope_de_consulta]] | 5 | 1 | 0 |
| [[envio_de_correo]] | 7 | 1 | 0 |
| [[solicitud_recuperacion_acceso]] | 15 | 4 | 0 |
