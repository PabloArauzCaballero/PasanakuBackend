# Matriz del recorrido de rutas del backoffice contra el stack LOCAL real (2026-12-09)

`yarn playwright test -c playwright.real.config.ts recorrido-de-rutas` (apps/backoffice/e2e-real/recorrido-de-rutas.real.ts). Sesión real con TOTP, 4 operadores sintéticos de dev, 56 rutas estáticas. Sin datos de personas.

| Ruta | Estado | Encabezado | HTTP ≥ 400 |
|---|---|---|---|
| `/acceso/cambiar-clave` | LIMPIA | Cambiar mi clave | — |
| `/acceso/invitacion` | LIMPIA | Esta invitación no se puede usar | — |
| `/acceso/recuperaciones` | LIMPIA | Recuperaciones de acceso | — |
| `/acceso/recuperar` | LIMPIA | No puedo entrar | — |
| `/admisiones` | LIMPIA | Solicitudes de ingreso a grupos | — |
| `/ayuda` | LIMPIA | Centro de tutoriales | — |
| `/configuracion` | LIMPIA | Configuración | — |
| `/configuracion/mensajeria` | LIMPIA | Mensajería | — |
| `/configuracion/parametros-financieros` | LIMPIA | Parámetros financieros | — |
| `/configuracion/reportes` | LIMPIA | Reportes | — |
| `/configuracion/tarifario` | LIMPIA | Historial del tarifario | — |
| `/contabilidad` | LIMPIA con OP_TES | Períodos contables | — |
| `/contabilidad/cobros` | LIMPIA con OP_TES | Cuentas por cobrar | — |
| `/contabilidad/compras` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/contabilidad/presupuesto` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/cumplimiento` | LIMPIA (redirige al índice del dominio: /cumplimiento/verificaciones) | Verificación de identidad | GET /api/v1/identidad/verificaciones → 422 |
| `/cumplimiento/actas` | LIMPIA | Actas de comité | — |
| `/cumplimiento/alertas` | LIMPIA con OP_CUM | Alertas de monitoreo | — |
| `/cumplimiento/bloqueos` | LIMPIA con OP_CUM | Bloqueos de autoridad | — |
| `/cumplimiento/casos` | LIMPIA con OP_CUM | Casos de investigación | — |
| `/cumplimiento/continuidad` | LIMPIA | Pruebas de continuidad | — |
| `/cumplimiento/cuentas-destino` | LIMPIA | Verificar una cuenta destino | — |
| `/cumplimiento/descargos` | LIMPIA con OP_CUM | Descargos por resolver | — |
| `/cumplimiento/participantes` | LIMPIA | Participantes | — |
| `/cumplimiento/riesgos/eventos` | LIMPIA | Eventos de riesgo operativo | — |
| `/cumplimiento/seguridad/incidentes` | LIMPIA | Incidentes de seguridad | — |
| `/cumplimiento/uif/reportes` | LIMPIA | Reportes a la UIF | — |
| `/cumplimiento/uif/requerimientos` | LIMPIA | Requerimientos de autoridad | — |
| `/cumplimiento/verificaciones` | LIMPIA con OP_CUM (1.ª pasada: 422 AP-CU01-13 porque `kyc` no tenía cuenta de servicio hacia identidad; con la cuenta sintética `cuenta_servicio_kyc.py` y `kyc` relanzado, sin errores) | Verificación de identidad | — |
| `/grupos` | LIMPIA | Grupos | — |
| `/operacion` | LIMPIA (redirige al índice del dominio: /operacion/recargas) | Recargas de saldo | — |
| `/operacion/cierres-diarios` | LIMPIA | Cierres diarios | — |
| `/operacion/custodia` | LIMPIA | Conciliación de custodia | — |
| `/operacion/desembolsos` | LIMPIA | Desembolsos | — |
| `/operacion/entregas` | LIMPIA con OP_TES | Mesa de entrega | — |
| `/operacion/estado` | LIMPIA | Arquitectura y estado del proyecto | — |
| `/operacion/pagos-simulados` | LIMPIA | Cargar pagos simulados | — |
| `/operacion/recargas` | LIMPIA | Recargas de saldo | — |
| `/operacion/reclamos` | LIMPIA | Reclamos | — |
| `/operacion/retiros` | LIMPIA con OP_TES | Retiros en revisión | — |
| `/operacion/reversos` | LIMPIA | Reversos | — |
| `/operacion/solicitudes-escaladas` | LIMPIA | Solicitudes de ingreso escaladas | — |
| `/publicidad` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/anunciantes` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/campanas` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/chat` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/desempeno` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/liquidacion` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/moderacion` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/publicidad/socios` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/sistemas` | LIMPIA (redirige al índice del dominio: /sistemas/servicios) | Estado de servicios | — |
| `/tablero` | LIMPIA | Tablero | — |
| `/tablero/catalogo-de-datos` | LIMPIA | Catálogo de datos | — |
| `/tablero/comercial` | SIN ACCESO: ningún operador sembrado tiene el permiso (la guardia redirige al tablero) | Tablero | — |
| `/tablero/financiero` | LIMPIA con OP_TES | Tablero financiero | — |
| `/tablero/sistemas` | LIMPIA | Tablero de sistemas | — |

Totales: 45 LIMPIAS · 11 SIN ACCESO (ningún operador sembrado tiene el permiso: `/contabilidad/compras`, `/contabilidad/presupuesto`, las 8 de `/publicidad*` y `/tablero/comercial`; la guardia redirige al tablero y no se probó su contenido) · 0 CON ERROR. Servicios arriba: identidad, aportes, cumplimiento, organizador, grupos, nucleo-financiero, auditoria, entregas, publicidad, garantia, notificaciones, tarifas, kyc (13) + MinIO. SIN gateway Kong (proxy por prefijo). No cubierto: estados `loading`/vacío/error por ruta (la fila origen H2.S0 los pedía), tres viewports y dos temas, rutas con parámetro, operadores con permisos de publicidad/comercial.
