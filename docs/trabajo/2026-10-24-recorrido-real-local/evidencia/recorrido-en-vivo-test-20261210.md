# Recorrido en vivo del backoffice en TEST — 2026-12-10

Backoffice desplegado (`test` en b35a32457), operador sintético real (clave + TOTP), 3 anchos (390/768/1440) × claro/oscuro.
Comando: `playwright test -c playwright.test-vivo.config.ts recorrido-3x2` (apps/backoffice). Capturas miradas y FUERA del repo: muestran nombres de cuentas de TEST.

## Rutas estáticas: 57 rutas, 342 capturas · respuestas ≥ 400: 0 · errores de consola: 0

| Ruta | Termina en | Título | Desborde máx. (px) |
|---|---|---|---|
| /tablero | igual | Tablero | 0 |
| /tablero/financiero | /tablero | Tablero | 0 |
| /tablero/sistemas | igual | Tablero de sistemas | 0 |
| /tablero/catalogo-de-datos | igual | Catálogo de datos | 0 |
| /tablero/comercial | /tablero | Tablero | 0 |
| /operacion | /operacion/recargas | Recargas de saldo | 0 |
| /operacion/reclamos | igual | Reclamos | 0 |
| /operacion/solicitudes-escaladas | igual | Solicitudes de ingreso escaladas | 0 |
| /operacion/retiros | /tablero | Tablero | 0 |
| /operacion/custodia | igual | Conciliación de custodia | 0 |
| /operacion/cierres-diarios | igual | Cierres diarios | 0 |
| /operacion/reversos | igual | Reversos | 0 |
| /operacion/desembolsos | igual | Desembolsos | 0 |
| /operacion/estado | igual | Arquitectura y estado del proyecto | 0 |
| /cumplimiento | /cumplimiento/verificaciones | Verificación de identidad | 0 |
| /cumplimiento/verificaciones | igual | Verificación de identidad | 0 |
| /cumplimiento/alertas | /tablero | Tablero | 0 |
| /cumplimiento/casos | /tablero | Tablero | 0 |
| /cumplimiento/uif/reportes | igual | Reportes a la UIF | 0 |
| /cumplimiento/uif/requerimientos | igual | Requerimientos de autoridad | 0 |
| /cumplimiento/continuidad | igual | Pruebas de continuidad | 0 |
| /cumplimiento/actas | igual | Actas de comité | 0 |
| /cumplimiento/riesgos/eventos | igual | Eventos de riesgo operativo | 0 |
| /cumplimiento/seguridad/incidentes | igual | Incidentes de seguridad | 0 |
| /admisiones | igual | Solicitudes de ingreso a grupos | 0 |
| /sistemas | /sistemas/servicios | Estado de servicios | 0 |
| /sistemas/servicios | igual | Estado de servicios | 0 |
| /sistemas/despliegues | igual | Despliegues e interruptores | 0 |
| /sistemas/base-de-datos | igual | Base de datos | 0 |
| /sistemas/respaldos | igual | Respaldos | 0 |
| /sistemas/proveedores | igual | Proveedores | 0 |
| /sistemas/outbox | igual | Outbox por servicio | 0 |
| /sistemas/webhooks | igual | Webhooks | 0 |
| /sistemas/accesos | igual | Revisión de accesos | 0 |
| /sistemas/incidentes | igual | Incidentes | 0 |
| /sistemas/usuarios-internos | igual | Usuarios internos | 0 |
| /sistemas/roles-internos | igual | Roles internos | 0 |
| /sistemas/permisos-internos | igual | Permisos internos | 0 |
| /sistemas/operaciones | igual | Operaciones del sistema | 0 |
| /sistemas/flujos | igual | Mapa de flujos del sistema | 0 |
| /sistemas/bitacora | igual | Registro del sistema | 0 |
| /sistemas/catalogos-operativos | igual | Catálogos operativos | 0 |
| /contabilidad | /tablero | Tablero | 0 |
| /contabilidad/presupuesto | /tablero | Tablero | 0 |
| /contabilidad/compras | /tablero | Tablero | 0 |
| /contabilidad/cobros | /tablero | Tablero | 0 |
| /ayuda | igual | Centro de tutoriales | 243 |
| /publicidad | /tablero | Tablero | 0 |
| /publicidad/anunciantes | /tablero | Tablero | 0 |
| /publicidad/campanas | /tablero | Tablero | 0 |
| /publicidad/moderacion | /tablero | Tablero | 0 |
| /publicidad/desempeno | /tablero | Tablero | 0 |
| /publicidad/liquidacion | /tablero | Tablero | 0 |
| /configuracion | igual | Configuración | 0 |
| /configuracion/tarifario | igual | Historial del tarifario | 0 |
| /configuracion/mensajeria | igual | Mensajería | 0 |
| /configuracion/reportes | igual | Reportes | 0 |

## Rutas con parámetro: 5 rutas, 30 capturas · respuestas ≥ 400: 1 · errores de consola: 1

| Ruta | Termina en | Título | Desborde máx. (px) |
|---|---|---|---|
| /cumplimiento/verificaciones/<uuid> | igual | (estado «no está en la cola», sin h1) | 0 |
| /operacion/recargas/<uuid> | igual | Recarga de saldo | 0 |
| /tablero/catalogo-de-datos/aportes/pago | igual | aportes.pago | 0 |
| /tablero/catalogo-de-datos/aportes/pago/ficha | igual | Configurar tabla | 0 |
| /sistemas/operaciones/src-cobroDeCuotaRetirado | igual | POST /aportes/obligaciones/{obligacionId}/pagos | 0 |

## Hallazgos

- `/ayuda` desborda 243 px en 390: `SelectorSegmentado` no envolvía. Ya corregido en dev (25a2cfc6a); entra con el próximo pase.
- Las rutas que terminan en `/tablero` son las que el rol ADMIN_PLATAFORMA no tiene (separación de funciones: contabilidad, alertas y casos, publicidad, retiros). El recorrido con los otros cinco roles es el de `recorrido-consolidado.md`.
- La única respuesta de error de las rutas con parámetro es la esperada: 404 de una recarga que no existe, mostrada como «No encontramos esa recarga».
- Expedientes de identidad reales: no se abrieron (fotos de personas, regla 90.2); se probó uno inexistente.
- Mutaciones por la interfaz: no se ejecutaron en TEST; están cubiertas contra identidad real en `roles-y-cuentas.real.ts` y `mesa-de-entrega.real.ts`.
