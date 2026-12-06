> **AVANCE: 5 / 13 — 38,5 %.**

# Reporte — Alta del token de dispositivo para push (estado intermedio de sesión)

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/push-alta-token-dispositivo` (incluye la fusión de `origin/claude/movil-firebase-push`, #685 no estaba mergeado)
- Peldaño de evidencia: backend `TESTED` (corridas previas a renombrar tests: web 8/8, integración con rol real 14/14); app `WRITTEN`; el trabajo queda en el más bajo: `WRITTEN`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1/M2 | `canal_vinculado.identificador`, `lista_supresion.identificador`, `envio_notificacion.destinatario` a VARCHAR(255) y `canal_vinculado.plataforma` (CK ANDROID/IOS) por la bóveda; regenerado | `generar_boveda.py`, `generar_ddl.py` ("Sin pendientes"), `verificar_boveda.py` | TODO OK |
| H1.S2.M1 | Contrato `PUT/DELETE /notificaciones/canal-push` | `./gradlew :servicios:notificaciones:compileJava` | compila |
| H1.S4.M1 | Kong ya cubre `/notificaciones/**` con JWT; no hace falta cambio | `python3 scripts/generar_gateway.py --verificar` | exit 0 |
| H1.S4.M2 | Cliente Dart regenerado (barrel con 2 exports nuevos) | `./gradlew :servicios:notificaciones:generarClienteDart` | OK |

## A medias
### H1.S3.M1–M3 — Implementación y tests backend
- Qué anda: alta/renovación/baja idempotentes, traspaso de dispositivo, concurrencia (bloqueo asesor), RLS real. `webTest` 8/8 y `integrationTest` 14/14 (XML de Gradle) con el rol `svc_notificaciones`.
- Qué no anda: nada en rojo conocido. Después de esas corridas renombré `@DisplayName` y fusioné dos tests de límite para alinear con `verificar_criterios` (que ahora da OK): esa evidencia venció.
- Qué falta: re-correr `webTest`, `integrationTest`, `contractTest` y `check` de `:servicios:notificaciones` y pegar conteos.
- Dónde quedó: commits en la rama; compila.

### H1.S3.M4 — El emisor usa el canal
- Qué anda: la consulta `canalVerificado` del emisor ve el token registrado y ninguno tras la baja.
- Qué no anda / falta: no se ejercitó un despacho CU-80/CU-83 completo con un token registrado por esta vía.

### H1.S5.M1/M2 — App
- Qué anda: adaptador `RegistroDeDispositivoNotificaciones`, baja al cerrar sesión, `SinEndpoint` retirado; tests escritos (adaptador 3 niveles, cierre con baja).
- Qué no anda / falta: `dart analyze --fatal-infos` y `flutter test` sin ejecutar (esperando `build_runner` de los 12 clientes). Se retiró el test «sinEndpoint» y se convirtió en uno sobre el adaptador real (el hueco ya no existe).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S6.M1 | TODO (parcial: `verificar_boveda` OK, `verificar_criterios` OK, `verificar_seguridad` OK, generadores regenerados y commiteados) | correr `:check` y análisis Dart |
| H1.S6.M2 | TODO | PR a `dev` (sin mergear) |

## Evidencia
Salidas en esta sesión (no pegadas literalmente aún en `evidencia/`): conteos de XML de Gradle citados arriba; deriva: esquema aplicado con `bd:aplicar` y columnas verificadas en Postgres (`identificador` 255, `plataforma` 10).

## No cubierto
Despacho real con FCM/APNs; multi-dispositivo; prueba visual (no hay cambio de UI); drift automatizado completo; suite de regresión del módulo.

## Desvíos del plan
- No se creó tabla: se usó `canal_vinculado`. Se añadió columna `plataforma`.
- Sin cambio en Kong (ya cubierto). Sin id de instalación: el recurso es el canal de la persona de la sesión.
- El catálogo de operaciones y Postman se regeneraron (el generador del catálogo escribe `servicio: "src"`, igual que las entradas ya existentes: defecto previo, no tocado).

## Riesgos residuales
Quien conozca el token de un aparato puede reclamarlo (traspaso); un solo dispositivo por persona.

## Decisiones y ambigüedades
- A1 DECISION_REQUIRED (Pablo): multi-dispositivo exige fan-out en el emisor.
- A2: `opt_in_en` queda NULL; confirmar con cumplimiento.
- A3: traspaso de token entre personas (confirmar con Pablo).
