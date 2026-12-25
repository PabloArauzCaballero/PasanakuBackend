# Recorrido del backoffice 3 viewports × claro/oscuro (stack local, operador sintético ADMIN)

Comando: `yarn playwright test -c playwright.real.config.ts recorrido-3x2 --trace off` → `1 passed (3.8m)` (dos corridas; la 2.ª con captura de errores de carga).
57 rutas × 6 combinaciones = 342 celdas; 342 capturas generadas fuera del repo (regla 40).

| Ruta | URL final | Desborde horizontal | Errores de carga |
|---|---|---|---|
| `/tablero` | `/tablero` | no | ninguno |
| `/tablero/financiero` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/tablero/sistemas` | `/tablero/sistemas` | no | ninguno |
| `/tablero/catalogo-de-datos` | `/tablero/catalogo-de-datos` | no | ninguno |
| `/tablero/comercial` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/operacion` | `/operacion/recargas` (redirigida: sin permiso/índice) | no | ninguno |
| `/operacion/reclamos` | `/operacion/reclamos` | no | ninguno |
| `/operacion/solicitudes-escaladas` | `/operacion/solicitudes-escaladas` | no | ninguno |
| `/operacion/retiros` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/operacion/custodia` | `/operacion/custodia` | no | ninguno |
| `/operacion/cierres-diarios` | `/operacion/cierres-diarios` | no | ninguno |
| `/operacion/reversos` | `/operacion/reversos` | no | ninguno |
| `/operacion/desembolsos` | `/operacion/desembolsos` | no | ninguno |
| `/operacion/estado` | `/operacion/estado` | no | ninguno |
| `/cumplimiento` | `/cumplimiento/verificaciones` (redirigida: sin permiso/índice) | no | GET /api/v1/identidad/verificaciones → 404 |
| `/cumplimiento/verificaciones` | `/cumplimiento/verificaciones` | no | ninguno |
| `/cumplimiento/alertas` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/cumplimiento/casos` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/cumplimiento/uif/reportes` | `/cumplimiento/uif/reportes` | no | ninguno |
| `/cumplimiento/uif/requerimientos` | `/cumplimiento/uif/requerimientos` | no | ninguno |
| `/cumplimiento/continuidad` | `/cumplimiento/continuidad` | no | ninguno |
| `/cumplimiento/actas` | `/cumplimiento/actas` | no | ninguno |
| `/cumplimiento/riesgos/eventos` | `/cumplimiento/riesgos/eventos` | no | ninguno |
| `/cumplimiento/seguridad/incidentes` | `/cumplimiento/seguridad/incidentes` | no | ninguno |
| `/admisiones` | `/admisiones` | no | ninguno |
| `/sistemas` | `/sistemas/servicios` (redirigida: sin permiso/índice) | no | ninguno |
| `/sistemas/servicios` | `/sistemas/servicios` | no | ninguno |
| `/sistemas/despliegues` | `/sistemas/despliegues` | no | ninguno |
| `/sistemas/base-de-datos` | `/sistemas/base-de-datos` | no | ninguno |
| `/sistemas/respaldos` | `/sistemas/respaldos` | no | ninguno |
| `/sistemas/proveedores` | `/sistemas/proveedores` | no | GET /api/v1/notificaciones/proveedores → 502; GET /api/v1/tarifas/costos-de-proveedor → 502 |
| `/sistemas/outbox` | `/sistemas/outbox` | no | ninguno |
| `/sistemas/webhooks` | `/sistemas/webhooks` | no | GET /api/v1/notificaciones/webhooks-recibidos → 502 |
| `/sistemas/accesos` | `/sistemas/accesos` | no | ninguno |
| `/sistemas/incidentes` | `/sistemas/incidentes` | no | ninguno |
| `/sistemas/usuarios-internos` | `/sistemas/usuarios-internos` | no | ninguno |
| `/sistemas/roles-internos` | `/sistemas/roles-internos` | no | ninguno |
| `/sistemas/permisos-internos` | `/sistemas/permisos-internos` | no | ninguno |
| `/sistemas/operaciones` | `/sistemas/operaciones` | no | ninguno |
| `/sistemas/flujos` | `/sistemas/flujos` | no | ninguno |
| `/sistemas/bitacora` | `/sistemas/bitacora` | no | ninguno |
| `/sistemas/catalogos-operativos` | `/sistemas/catalogos-operativos` | no | ninguno |
| `/contabilidad` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/contabilidad/presupuesto` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/contabilidad/compras` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/contabilidad/cobros` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/ayuda` | `/ayuda` | 390/light:252px, 390/dark:252px | ninguno |
| `/publicidad` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/publicidad/anunciantes` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/publicidad/campanas` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/publicidad/moderacion` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/publicidad/desempeno` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/publicidad/liquidacion` | `/tablero` (redirigida: sin permiso/índice) | no | ninguno |
| `/configuracion` | `/configuracion` | no | ninguno |
| `/configuracion/tarifario` | `/configuracion/tarifario` | no | GET /api/v1/tarifas/tarifarios → 502 |
| `/configuracion/mensajeria` | `/configuracion/mensajeria` | no | GET /api/v1/notificaciones/plantillas → 502 |
| `/configuracion/reportes` | `/configuracion/reportes` | no | ninguno |
