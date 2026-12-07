> **AVANCE: 13 / 13 — 100,0 %.**

# Reporte — Alta del token de dispositivo para push (notificaciones + app)

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/push-alta-token-dispositivo` (incluye la fusión de `origin/claude/movil-firebase-push`: #685 no estaba mergeado al correr)
- Peldaño de evidencia: backend y app `TESTED` (tests dirigidos y regresión del servicio en verde; sin E2E contra FCM/APNs reales ni stack completo con la app). El trabajo queda en `TESTED`, no `VERIFIED`.

## Qué cambió
- **Emisor/tabla (descubrimiento):** el emisor de #642 lee `notificaciones.canal_vinculado` (`tipo='PUSH'`, `verificado`, `estado='ACTIVO'`) con `fetchOne` (una fila PUSH activa por persona). No se creó tabla nueva; `identidad.dispositivo.token_push` es de otro servicio (regla 98.1) y el emisor no lo usa.
- **Bóveda (97.1):** `identificador` (canal_vinculado, lista_supresion) y `destinatario` (envio_notificacion) VARCHAR(150)→(255) (un token FCM mide ~163 y habría dado 500); `canal_vinculado.plataforma` VARCHAR(10) CK `ANDROID|IOS`, nullable. Regenerado con `generar_boveda` y `generar_ddl`.
- **Contrato:** `PUT/DELETE /notificaciones/canal-push` (token en el cuerpo, lista blanca, errores `AP-CU80-06`/`07`), escenarios en el CU-80.
- **Servicio:** `GestionarCanalPush` + `CanalPushRepositorio` (jOOQ), persona siempre de la sesión (`@Permiso("PARTICIPANTE")`), bloqueo asesor por token y por persona, traspaso de dispositivo como sistema acotado (`Datos.comoSistema`).
- **Gateway:** sin cambio (Kong ya cubre `/notificaciones/**` con JWT; `generar_gateway --verificar` exit 0).
- **App:** `RegistroDeDispositivoNotificaciones` sobre el cliente generado reemplaza a `RegistroDeDispositivoSinEndpoint` (retirado, junto al valor `sinEndpoint`); baja del canal al cerrar sesión; degradación: cualquier falla → sin push, la bandeja sigue.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1/M2 | Esquema por la bóveda | `generar_boveda.py` (`sin_resolver: []`), `generar_ddl.py` ("Sin pendientes"), `verificar_boveda.py` | TODO OK |
| H1.S2.M1 | Contrato y servidor generado | `./gradlew :servicios:notificaciones:compileJava` | exit 0 |
| H1.S3.M1–M3 | Alta/renovación/baja idempotentes, traspaso, concurrencia, RLS real, matriz negativa | `./gradlew :servicios:notificaciones:check :…:integrationTest :…:contractTest` | exit 0; webTest 55/0 fallos, test 93/0, testBarrido 2/0, integrationTest 166/0 (conteos de los XML de Gradle) |
| H1.S4.M1 | Ruta ya expuesta por Kong | `python3 scripts/generar_gateway.py --verificar` | exit 0 |
| H1.S4.M2 | Cliente Dart regenerado (barrel +2 exports) | `./gradlew :servicios:notificaciones:generarClienteDart` + `build_runner` | OK |
| H1.S5.M1/M2 | Adaptador y baja en la app | `dart format --set-exit-if-changed`, `dart analyze --fatal-infos` ("No issues found!"), `flutter test` (6 archivos) | 43 pruebas pasan |
| H1.S6.M1 | Gates | `verificar_boveda`, `verificar_seguridad`, `verificar_criterios` | exit 0 los tres; generadores (ddl, semillas, postman, catálogo, gateway) sin diff |
| H1.S3.M4 | El emisor REAL (consumidor → CU-80 → CU-83 → `EnrutadorDePush`) despacha por el canal registrado con `GestionarCanalPush` y no por el dado de baja | `./gradlew :servicios:notificaciones:integrationTest --tests '*CanalRegistradoEnElEmisorResilienciaTest'` | PASS: 5 tests, 0 fallos/errores (registrado recibe el push; token rotado → solo el nuevo; tras la baja no sale push; sin canal no sale; FCM rechaza el token → canal `NO_ALCANZABLE`). Contra DOBLE DECLARADO de FCM/APNs (`BaseDePushDelChat`, regla 65) |
| H1.S6.M2 | PR a `dev`, sin mergear | `gh api …/pulls` | ver el PR |

### Evidencia 97.7 y 90.6
- **Deriva:** `bd:aplicar` aplicó el DDL generado; en Postgres `identificador`=255, `plataforma`=10; `verificar_boveda` OK. Consultas: filas huérfanas (usuario inexistente) 0; (tipo, identificador) duplicados 0; personas con >1 PUSH ACTIVO 0. No se tocaron seeds (segunda corrida: n/a).
- **Amenaza → control → test:** alta/baja a nombre de otra persona → usuario solo de `SesionDeLaPeticion`, `usuarioId` en el cuerpo da 400 (`CanalPushWebTest`), RLS `svc_notificaciones` (`CU80CanalPushTest`: «rechaza: la baja de Beto no toca el canal de Ana»); sin token 401, rol sin `PARTICIPANTE` 403; token en logs/URL/respuesta → no se devuelve ni se registra (verificado en web test y mensajes de error); carrera/duplicado → bloqueo asesor + `UNIQUE (tipo, identificador)` (8 altas paralelas = 1 fila; 8 tokens paralelos = 1 activo; 2 personas = 1 fila).
- **Idempotencia:** mismo alta dos veces → mismo `id`, una fila (`CU80CanalPushTest`).
- **Riesgo residual:** quien conozca el token de un aparato puede reclamarlo (traspaso); un solo dispositivo por persona.

## A medias
Ninguna.

## Pendiente
Ninguno aparte de lo anterior.

## No cubierto
H1.S3.M4 quedó verificado contra un doble de FCM/APNs; el envío a FCM real sigue sin ejercitarse (A4). Corrida de cierre: `:servicios:notificaciones:check` y `integrationTest` exit 0 — webTest 55/0, test 93/0, testBarrido 2/0, integrationTest 175/0 (XML de Gradle, Postgres 16 desechable).
Entrega real por FCM/APNs; app contra un backend real (los tests de la app usan un transporte HTTP doble, declarado); multi-dispositivo; prueba visual (sin cambio de UI); suites completas de `apps/movil` (solo los 6 archivos relacionados + `dart analyze` global); regresión de otros servicios.

## Desvíos del plan
- Sin id de instalación: el recurso es el canal de la persona de la sesión (el emisor admite una fila por persona).
- Sin cambio en Kong (ya cubierto).
- Se añadió la columna `plataforma` (el pedido la exigía como concepto codificado).
- Se partió el test de integración en tres archivos por el límite de 300 líneas; se fusionaron dos tests de límite en uno sin quitar aserciones; se retiró el test «sinEndpoint» y se convirtió en uno sobre el adaptador real (el hueco dejó de existir).
- `SeguridadWebTest` y 6 web tests existentes recibieron un `@MockitoBean` del nuevo servicio (el controlador lo inyecta).
- Defecto previo no tocado: `generar_catalogo_operaciones.py` escribe `servicio: "src"` (igual que las entradas existentes); y `dev` tenía deriva entre `docs/Modelos` y su generador (79 archivos), por lo que solo se commitearon las notas de las entidades afectadas.

## Decisiones y ambigüedades
- **A1 DECISION_REQUIRED (Pablo):** multi-dispositivo exige fan-out en CU-80/83.
- **A2:** `opt_in_en` queda NULL (el consentimiento lo da el permiso del sistema operativo; el emisor no lo exige). Confirmar con cumplimiento.
- **A3:** traspaso del token a la persona autenticada si la anterior no cerró sesión. Confirmar con Pablo.
- Observación: `destinatario` de `envio_notificacion` guarda el token (existente); revisar minimización (regla 90.2.1).
