# Plan — Alta del token de dispositivo para push (notificaciones + app)

- Fecha: 2026-12-06 · Repos afectados: PasanakuBackend (servicios/notificaciones, docs/entidades, sql, gateway, clientes/dart, apps/movil) · Predecesor: PR #642 (emisor FCM/APNs), PR #685 (Firebase en la app; no estaba mergeado: se fusionó `origin/claude/movil-firebase-push` en esta rama)
- Resultado observable: una persona con sesión en la app abre la app, el token FCM llega a `notificaciones` por un endpoint publicado, queda como canal `PUSH` activo de ESA persona y el emisor de #642 lo usa; al cerrar sesión deja de recibir.
- Kill-test: `PUT` del token con la sesión de A y luego consulta SQL: no existe fila `PUSH` ACTIVO de A con ese identificador; o con la sesión de B se puede tocar el canal de A.

## Hechos del descubrimiento (con ruta)
- El emisor NO busca tokens en una tabla de dispositivos: `NotificacionRepositorio.canalVerificado` lee `notificaciones.canal_vinculado` (`tipo='PUSH'`, `verificado`, `estado='ACTIVO'`, `identificador`=token) con `fetchOne` → admite **una** fila PUSH activa por usuario (`servicios/notificaciones/.../infraestructura/NotificacionRepositorio.java:110`). `CanalesDePush.marcarNoAlcanzable` ya marca `NO_ALCANZABLE` por token.
- `identidad.dispositivo.token_push` existe pero es de OTRO servicio (regla 98.1: no se lee su base) y el emisor no lo usa → no se usa.
- Existe `canal_vinculado` en la bóveda (`docs/entidades/05_notificaciones.puml:555`): **no se crea tabla ni catálogo paralelo** (97.4.6).
- Defecto real: `identificador`/`destinatario` son `VARCHAR(150)` y un token FCM mide ~163 caracteres → habría 500 al registrar y al encolar un envío. Se ensancha a 255 por la bóveda (canal_vinculado.identificador, lista_supresion.identificador, envio_notificacion.destinatario).
- RLS: `canal_vinculado` es `visible_por_titular` (`sql/40_reglas/restricciones.sql:1920`): el titular solo ve/escribe sus filas.
- Permiso de participante: `@Permiso("PARTICIPANTE")`. Usuario siempre de `SesionDeLaPeticion`, nunca del cuerpo.

## Alcance
- IN: contrato OpenAPI `PUT/DELETE /notificaciones/canal-push`; ensanche de 3 columnas en la bóveda + regeneración; caso de uso + repositorio jOOQ; ruta en Kong; cliente Dart regenerado; adaptador real en la app con degradación; tests (unit, integración Postgres, contrato, autorización negativa, idempotencia); gates; REPORTE.
- OUT: multi-dispositivo por usuario (el emisor usa `fetchOne`), cambiar el emisor, preferencias de categoría, APNs directo (la app manda el token FCM), proyecto Firebase real.
- Ambigüedades registradas:
  - **A1 DECISION_REQUIRED** multi-dispositivo (teléfono + tablet): hoy una fila PUSH activa por usuario; un segundo dispositivo desactiva el primero. Soportarlo exige fan-out en CU-80/83 (decisión de producto). Confirmar con Pablo.
  - **A2** `opt_in_en` se deja NULL: el consentimiento push lo da el permiso del sistema operativo; el emisor no lo exige. Confirmar con cumplimiento si debe registrarse.
  - **A3** Traspaso de dispositivo: si el token ya estaba en la fila de OTRA persona (sesión cerrada sin baja), pasa a la persona autenticada (el token identifica al aparato, no a la persona).

## H1 — El token llega y el emisor lo usa
**CA:** Dado un participante autenticado, cuando la app hace PUT con su token y plataforma, entonces `canal_vinculado` tiene UNA fila PUSH ACTIVO verificada suya; repetir el PUT no crea otra; con otra sesión no se puede registrar/borrar el canal ajeno; al cerrar sesión (DELETE) el canal queda `DADO_DE_BAJA` y CU-80 ya no despacha por PUSH.
**DoD:** `./gradlew :servicios:notificaciones:check` en verde con conteos; deriva de esquema en verde; generadores sin diff.
**Estado:** TODO

### H1.S1 — Esquema por la bóveda
**CA:** Un token de 255 caracteres cabe en las tres columnas; la deriva es cero.
**DoD:** `generar_boveda.py` sin_resolver [], `generar_ddl.py` "Sin pendientes", `verificar_boveda.py` TODO OK.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Ensanchar `identificador` (canal_vinculado, lista_supresion) y `destinatario` (envio_notificacion) a VARCHAR(255) en el .puml (2 bloques) | los .puml dicen 255 | `grep -n "VARCHAR(255)" docs/entidades/05_notificaciones.puml` | HECHO |
| H1.S1.M2 | Regenerar bóveda + DDL + semillas | solo cambian las 3 columnas | `python3 scripts/generar_boveda.py && python3 scripts/generar_ddl.py && python3 scripts/verificar_boveda.py` | HECHO |

### H1.S2 — Contrato
**CA:** el OpenAPI publica alta/renovación y baja; el token va en el cuerpo; `plataforma` ANDROID/IOS; lista blanca; errores del contrato.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Operaciones `registrarCanalPush` (PUT) y `darDeBajaCanalPush` (DELETE) + esquemas | generan interfaz sin error | `./gradlew :servicios:notificaciones:compileJava` → exit 0 | HECHO |

### H1.S3 — Implementación
**CA:** idempotente, atómica, sin token en logs, autorización por objeto.
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Repositorio jOOQ `CanalPushRepositorio` (upsert bajo bloqueo asesor, baja, traspaso) | PUT×2 = 1 fila | test de integración Postgres | HECHO |
| H1.S3.M2 | Caso de uso + controlador (`@Permiso("PARTICIPANTE")`, usuario de la sesión) | 200/204/422/401/403 | tests web | HECHO |
| H1.S3.M3 | Tests: unitarios, integración, matriz negativa, idempotencia, concurrencia, token no logueado | todos verdes | `./gradlew :servicios:notificaciones:check` | HECHO |
| H1.S3.M4 | Prueba del emisor: CU-80 usa el canal registrado y no el dado de baja | despacha / no despacha | test dirigido | HECHO — `chat/CanalRegistradoEnElEmisorResilienciaTest`: 5 tests, 0 fallos (registrado, rotado, baja, sin canal, token rechazado → NO_ALCANZABLE); contra doble de FCM declarado |

### H1.S4 — Gateway y cliente
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | `generar_gateway.py` expone la ruta (con autenticación) | ruta en Kong y sin diff al regenerar | `python3 scripts/generar_gateway.py` + `git diff --stat` | HECHO |
| H1.S4.M2 | Cliente Dart regenerado | trae `registrarCanalPush` | tarea Gradle del cliente + `git diff --stat clientes/dart/notificaciones` | HECHO |

### H1.S5 — App
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S5.M1 | `RegistroDeDispositivoNotificaciones` sobre el cliente generado; falla → `fallaTransitoria`/`rechazado`, nunca excepción; token fuera de logs | 3 niveles (correcto/límite/inválido) | `flutter test` del adaptador | HECHO |
| H1.S5.M2 | Cablear en producción en lugar de `SinEndpoint`; baja al cerrar sesión | la app usa el adaptador real | `dart analyze --fatal-infos` | HECHO |

### H1.S6 — Gates y cierre
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S6.M1 | `verificar_boveda.py`, `verificar_seguridad.py`, `verificar_criterios.py`, generadores sin diff | todos OK | salidas pegadas | HECHO |
| H1.S6.M2 | REPORTE.md, PR a dev (sin mergear) | PR abierto | `gh api` | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| RLS impide ver el token de otra persona (traspaso) | UQ violada → 500 | traspaso con contexto de sistema acotado, con test |
| Falta de Docker/Flutter en la sesión | verificación BLOQUEADA | declarar el peldaño real |
