# Reporte — EJEC2: step-up con contexto RLS, barrido con el rol real, PUT de roles, aviso de acceso y AP-CU08-12

> **AVANCE: 30 / 32 — 93,8 %.** Suites de CI de identidad y notificaciones en verde (local); barrido opcional con `svc_identidad`: 48 en rojo, todos de prueba (clases A/B). 1 BLOQUEADO (`DECISION_REQUIRED`), 1 DESCARTADO en esta sesión (retiro de B-05; el riesgo R2-01 se cerró con 410).

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec2-seguridad-rls` (desde `dev` da44e755). Sin PR.
- Peldaño de evidencia: **`TESTED`** en identidad y notificaciones (pruebas de integración contra PostgreSQL 16 real
  con los roles reales `svc_identidad` / `svc_notificaciones`, más los gates locales de la CI). **No `VERIFIED`**: sin
  despliegue, sin broker Kafka real, sin el backoffice ejercitando los endpoints. Ver "No cubierto".
- Entorno: Testcontainers con `postgres:16` desde `mirror.gcr.io` (Docker Hub devolvió 429), Ryuk desactivado; base
  descartable `pg-jooq` en 5433 con `sql/aplicar.sql` para la generación de jOOQ. Datos sintéticos.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | B-03: aprobar una recuperación con `svc_identidad` deja la solicitud APROBADA y consume la evidencia (sin 42501); doble uso → AP-CU08-09; autoaprobación → AP-CU09-09 sin gastar la evidencia | `./gradlew :servicios:identidad:integrationTest --tests '*CU09RecuperacionConRolRealTest'` | PASS 3/3 — `evidencia/h1-b03-rol-real.txt` |
| H1.S1.M2 | Rojo "antes": con el consumo sin contexto (d76f06c0) las 3 fallan con RLS de `evidencia_step_up_consumida` | ídem, con el cambio temporal revertido | FAIL esperado 3/3 — ídem |
| H2.S1.M1 | Modo barrido opt-in `-Paportaya.pruebas.rol=svc_identidad`; sin la propiedad la suite no cambia | `./gradlew :servicios:identidad:integrationTest` | 310/310 antes y después — `evidencia/h2m1-modo-barrido-apagado.txt` |
| H2.S1.M2 | Barrido de toda la suite de integración de identidad con el rol real y clasificación de cada fallo | `… -Paportaya.pruebas.rol=svc_identidad` + `clasificar.py` | 89 → 59 → 48 fallos, los 48 finales todos de prueba — `evidencia/barrido-identidad.md` |
| H2.S1.M3 | CU-134 `revelar` consume la evidencia con el contexto fijado | `--tests '*CU134StepUpConRolRealTest'` | rojo 3/3 antes, verde después — `evidencia/h2m3-cu134-rol-real.txt` |
| H2.S1.M4 | CU-134 decidir/resolver/liberar (`EfectosDeMedida.exigirSegundoFactor`) con el contexto fijado | ídem (`decidirConElRolReal`) | ídem |
| H2.S1.M5 | Iniciar el TOTP ya no hace `DELETE` en `factor_mfa` (que `svc_identidad` no tiene): reusa la fila pendiente | barrido de `CU04TotpTest` | 5 fallos → 0 — `evidencia/barrido-identidad.md` |
| H2.S1.M6 | Inventario de los demás servicios: RLS por esquema, step-up de nucleo-financiero, 5 `DELETE` sin GRANT reproducidos | psql con cada rol | `evidencia/barrido-otros-servicios.md`, `evidencia/b04-delete-sin-grant.txt` |
| H2.S1.M7 | El intento de canjear la invitación ajena vuelve a dejar el rastro `CANAL_NO_COINCIDE` con el rol real | barrido de `CU69AuditoriaDeIntentosTest` | 1 fallo → 0 |
| H2.S1.M8 | Semillas de prueba como dueño en modo barrido (ya no tapan caminos de producción) | barrido completo | los 48 restantes: 30 clase A, 18 clase B |
| H2.S1.M9 | `CU134Test.criterio3` dentro de transacción (TEST_BUG destapado por el arreglo) | `./gradlew :servicios:identidad:integrationTest` | 316/316 |
| H3.S1.M1 | B-05: ningún cliente llama `PUT /usuarios-internos/{id}/roles` | grep en apps, clientes, packages, postman | `evidencia/b05-llamadores.txt` |
| H4.S1.M1 | Descubrimiento del consumidor, catálogo y plantillas | lectura | hechos en PLAN.md |
| H4.S1.M2 | Semilla `ACCESO_DE_OPERADOR_CAMBIADO` + plantilla CORREO `es-BO`, idempotente | `generar_semillas.py` + psql ×2 en base nueva | 38/123/123 en las dos corridas — `evidencia/h4m2-semilla.txt` |
| H4.S1.M3 | CU-80 encuentra las plantillas sembradas (`es-BO`) | `--tests '*CU80AvisoDeAccesoTest'` | rojo AP-CU80-01 antes, verde después — `evidencia/h4-b06-aviso-de-acceso.txt` |
| H4.S1.M4 | Caso de uso + borde Kafka; arquitectura | `:servicios:notificaciones:test --tests '*ArquitecturaTest'` | 5/5 |
| H4.S1.M5 | Aviso con `svc_notificaciones` y semilla real: correcto, duplicado, sin correo, rechazos; borde Kafka | integración 4/4 + unitaria 4/4 | ídem |
| H4.S1.M6 | CU-80 con flujo y escenarios del aviso | `verificar_criterios.py`, `verificar_boveda.py` | sin divergencias / bóveda en verde |
| H5.S1.M1 | B-07: flujo alternativo de AP-CU08-12 y dos escenarios en CU-08 | `grep -n AP-CU08-12` | 4 apariciones — `evidencia/b07-ap-cu08-12.txt` |
| H5.S1.M2 | Bóveda | `python3 scripts/verificar_boveda.py` | bóveda en verde |
| H5.S1.M3 | Escenarios de AP-CU08-12 con su prueba (`CU08ListadoDelPersonalTest`, paginación con `svc_identidad`) | `--tests '*CU08ListadoDelPersonalTest'` + `verificar_criterios.py` | 2/2, sin divergencias |
| H6.S1.M1–M4 | Formato, `check`, `testBarrido`, regresión de los dos servicios, piso de cobertura, `sql/` sin deriva | ver `evidencia/gates.txt` | identidad 155/227/318 · notificaciones 31/47/80 · cobertura sin violación · `sql/` sin diferencias |

## A medias

### H2 — B-04 (hito)
- Qué anda: todo el barrido de identidad, sus cuatro correcciones y el inventario de los demás servicios (arriba).
- Qué no anda: CU-135 **editar un rol personalizado quitándole permisos** falla con el rol real:
  `RolesPersonalizadosRepositorio.java:143` hace `DELETE FROM identidad.rol_permiso` y `svc_identidad` no tiene DELETE
  (`evidencia/b04-delete-sin-grant.txt`: `permission denied for table rol_permiso`). Las pruebas de CU-135 no tienen
  una edición exitosa que quite permisos, por eso el barrido no lo mostró.
- Qué falta exactamente: decidir el modelo (conceder DELETE sobre la tabla de enlace, o modelar la vigencia del
  permiso con `retirado_en`); después, el cambio en `scripts/generar_ddl.py`/`docs/entidades` y en el repositorio, y una
  prueba de editar quitando permisos con `svc_identidad`.
- Dónde quedó: sin cambio de código; anotado en el plan (H2.S1.M10) y en `evidencia/barrido-otros-servicios.md`.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M10 | BLOQUEADO — `DECISION_REQUIRED` | Pablo decide el modelo de permisos de `rol_permiso` (DELETE o vigencia); el cambio vive en `sql/` generado, fuera de esta sesión |
| H3.S1.M2 | DESCARTADO en esta sesión (decisión de la orquestadora: "si B-05 exige tocar apps/, registralo") | Retirar el PUT obliga a regenerar `apps/backoffice/.../operaciones.json`, `flujos.json` y `servicios/auditoria/.../catalogo-operaciones.json` (gate `ci.yml:286-296`). Lo hace una sesión con ese alcance; nadie lo llama hoy. **Riesgo R2-01 cerrado aparte con 410** (no depende del retiro). Parche listo: `evidencia/b05-retiro-put-roles.patch` |

## Correcciones de REV-2 (`claude/mvp-rev2-seguridad` @ c161677a, `docs/trabajo/2026-12-01-rev2-seguridad/INFORME.md`)

| ID | Qué se hizo | Comando | Resultado |
|---|---|---|---|
| R2-01 (Alta) | `PUT /usuarios-internos/{id}/roles` responde **410 `AP-CU08-16` OPERACION_RETIRADA** sin efecto (`UsuariosInternosController.asignarRolesUsuarioInterno`, patrón `OperacionRetirada` de plataforma). Se eligió 410 y no step-up: agregar `evidenciaMfa` al DTO cambia `operaciones.json` (apps) y el catálogo de auditoría (comprobado); el 410 declarado no cambia ningún catálogo (comprobado). Contrato, Postman y CU-08 actualizados | `./gradlew :servicios:identidad:webTest --tests '*UsuariosInternosControllerWebTest'` | antes: `Status expected:<410> but was:<200>`; después: con `USUARIOS_INTERNOS_GESTIONAR` o `ACCESOS_ADMINISTRAR` → 410 sin invocar el caso de uso; `PARTICIPANTE` → 403; sin sesión → 401 (`evidencia/r2-01-put-roles-410.txt`) |
| R2-05 (Media) | `CU04TotpConRolRealTest` y `CU69CanjeConRolRealTest` corren SIEMPRE con `svc_identidad` (modo por defecto, el de la CI) | `./gradlew :servicios:identidad:integrationTest --tests '*CU04TotpConRolRealTest' --tests '*CU69CanjeConRolRealTest'` | sin el arreglo (archivos de `dev` da44e755): 2/3 en rojo (`permission denied for table factor_mfa`; rastro `[]` en vez de `CANAL_NO_COINCIDE`); con el arreglo 3/3 (`evidencia/r2-05-ci-protege.txt`) |
| R2-04 (Media) | Afirmación corregida en "Riesgos residuales"; brecha de plataforma (sin DLQ) registrada con archivo:línea | lectura de `ConfiguracionMensajeria.java:62-64` | no ejercitado con broker |
| R2-07 (Baja) | Parche del retiro completo de B-05 en `evidencia/b05-retiro-put-roles.patch` (contrato, controlador, caso de uso, repositorio, `RotacionDeRolesInternos`, catálogos de apps y auditoría, Postman, ejemplo del simulador, CU-08; la prueba GU-13 pasa a la ruta vigente en `CU08RolNoAsignableTest`). **No aplicado** | `git apply --check` en esta rama; en un worktree: `check`, `webTest`, integración afectada | `git apply --check: OK`; web 226/0; integración 9/0. Limitación: el caso GU-13 del rol de GRUPO no se migró (solo el de servicio) |
| R2-06 (Baja) | Registrada: plantilla provisional sembrada `APROBADA` con `vigente_desde 2026-01-01` (anterior a su redacción); el texto ("si no lo reconocés, avisá al oficial de cumplimiento") también llega a los oficiales. Confirmar con producto antes de desplegar (A4) | — | abierta |
| R2-08 (Baja) | Registrada: `AvisoDeAccesoDeOperador` despacha a cualquier UUID de `destinatarios` (hasta 50) sin verificar que sea operador u oficial; mitigado por texto fijo y `accion` en lista blanca. Falta ACL de escritura del tema solo para identidad (no verificada) o validación contra identidad (regla 98.6.3) | — | abierta |
| R2-09 (Baja) | Primera línea corregida | — | — |
| R2-02, R2-03 | **No tocadas** por indicación de la orquestadora: brecha transversal B-08 (GRANT de DELETE en el generador de DDL), otra sesión | — | — |

```text
$ ./gradlew :servicios:identidad:spotlessCheck :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest :servicios:identidad:jacocoTestCoverageVerification --continue
EXIT=0
[integrationTest] clases=64 tests=321 failures=0 errors=0 skipped=0
[test]            clases=21 tests=155 failures=0 errors=0 skipped=0
[webTest]         clases=35 tests=228 failures=0 errors=0 skipped=0
```

## Seguridad (regla 90.6)

| Amenaza | Control (archivo:línea) | Prueba negativa | Resultado | Riesgo residual |
|---|---|---|---|---|
| Acto con step-up que en producción responde 500 (42501) y deja al operador sin poder aprobar una recuperación / revelar / decidir una medida; o, peor, que alguien "arregle" quitando el step-up | `ReglasDeGobierno.java:46`, `CU134ConsultarParticipante.java:142`, `EfectosDeMedida.java:192`: el consumo de la evidencia va dentro de `datos.conContexto` | doble uso de la misma evidencia → AP-CU08-09 / AP-CU134-03; autoaprobación → AP-CU09-09 sin gastar evidencia (`CU09RecuperacionConRolRealTest`, `CU134StepUpConRolRealTest`) | PASS con `svc_identidad` | resolver y liberar comparten el método pero no tienen prueba propia con rol real |
| Enrolar el TOTP imposible con el rol real (bloquea el alta del operador con factor) | `FactorTotpRepositorio.java:65`: UPDATE de la fila pendiente (pisa el secreto viejo, que deja de servir para confirmar) | `CU04TotpTest` en barrido: código incorrecto, enrolamiento ajeno, confirmación | PASS (0 fallos en barrido 3) | dos inicios concurrentes del mismo usuario pueden dejar dos filas pendientes (igual que antes con DELETE+INSERT) |
| Intento de canje de una invitación ajena sin rastro (auditoría ciega a un ataque de enumeración de tokens) | `ConsumirInvitacion.java:53`: la búsqueda del token va con `Datos.comoSistema`; la decisión sigue con el contexto de quien canjea y no se devuelve nada de la fila | `CU69AuditoriaDeIntentosTest` (canal ajeno, código incorrecto) en barrido | PASS | `comoSistema` amplía la lectura a esa única consulta; revisión independiente recomendada |
| Aviso de acceso duplicado o ajeno al contrato | `AvisoDeAccesoDeOperador.java:105` (`evento_consumido` por `event_id`), `:125` (clave `event_id:destinatario`), `:66` (`deV1`: versión, evento, canal); `ConsumidorDeAvisosDeAccesoKafka.java:59,100` (tipo y cabeceras) | mismo `event_id` dos veces → una notificación; v2, SMS, sin destinatarios, >50, sin `event_id`, no JSON → rechazo | PASS (`CU80AvisoDeAccesoTest` con `svc_notificaciones`, `ConsumidorDeAvisosDeAccesoTest`) | un aviso que falla siempre se descarta tras ~10 s sin cola muerta (R2-04, brecha de plataforma) |
| Datos personales en el aviso | la carga solo trae UUID; el correo sale de `canal_vinculado`; la plantilla no nombra al afectado ni lleva enlaces | `avisoConCorreoVerificado` verifica el texto renderizado (acción legible, sin `{{`) | PASS | ver "No cubierto": hoy nada de producción llena `canal_vinculado` de los operadores |

## Datos y esquema (regla 97.7)
- Qué cambió en la fuente de verdad: `seeders/minimos/15-eventos-y-plantillas.json` (+1 evento, +1 plantilla, +1 versión);
  `sql/60_semillas/15-eventos-y-plantillas.sql` regenerado con `scripts/generar_semillas.py`. Sin cambios de DDL.
- Aplicación y segunda corrida: `evidencia/h4m2-semilla.txt` (base nueva, dos corridas, 38 eventos / 123 plantillas /
  123 versiones en ambas).
- Deriva: `generar_ddl.py` + `generar_semillas.py` → `git diff --quiet -- sql/` sin diferencias (`evidencia/gates.txt`).
- Procedencia: el texto de la plantilla es redacción provisional de esta sesión (A4), no dato de catálogo externo.

## Entre servicios (regla 98.8)
- Saltos: identidad (outbox `identidad.aviso_de_acceso_solicitado`) → relevo → Kafka `aportaya.identidad.aviso_de_acceso_solicitado`
  → notificaciones (`ConsumidorDeAvisosDeAccesoKafka` → `AvisoDeAccesoDeOperador` → CU-80).
- Contrato: forma v1 de CU-08; probada del lado consumidor contra el sobre de `EnvelopeDeEvento` (doble declarado). **Sin
  prueba de contrato del lado productor** en esta sesión.
- Duplicado: PASS (mismo `event_id` dos veces → una notificación por destinatario, una fila en `evento_consumido`).
- Caída del dependido / traza con `correlationId` a través de los servicios: **no ejercitado** (sin broker).
- Inconsistencia si falla en el medio: todo el aviso (consumo + notificaciones) es una transacción; si falla, nada queda
  y Kafka lo reentrega mientras dure la espera de la plataforma (~10 s); después se descarta (R2-04).

## Evidencia
Índice de `evidencia/`: `h1-b03-rol-real.txt` · `h2m1-modo-barrido-apagado.txt` · `barrido-identidad.md` (+
`barrido-1-crudo.txt`, `barrido-2-antes-de-corregir.txt`, `barrido-3-despues.txt`, `clasificar.py`, `resumen.py`) ·
`h2m3-cu134-rol-real.txt` · `barrido-otros-servicios.md` · `b04-delete-sin-grant.txt` · `deletes.py` ·
`b05-llamadores.txt` · `r2-01-put-roles-410.txt` · `r2-05-ci-protege.txt` · `b05-retiro-put-roles.patch` · `b07-ap-cu08-12.txt` · `h4m2-semilla.txt` · `h4-b06-aviso-de-acceso.txt` · `gates.txt`.

```text
$ ./gradlew :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --continue
EXIT=0
[integrationTest] clases=62 tests=318 failures=0 errors=0 skipped=0
[test]            clases=21 tests=155 failures=0 errors=0 skipped=0
[webTest]         clases=35 tests=227 failures=0 errors=0 skipped=0
$ ./gradlew :servicios:notificaciones:test :servicios:notificaciones:webTest :servicios:notificaciones:integrationTest --continue
EXIT=0
[integrationTest] clases=13 tests=80 failures=0 errors=0 skipped=0
[test]            clases=4 tests=30 failures=0 errors=0 skipped=0   (31 tras agregar los casos de cobertura)
[webTest]         clases=9 tests=47 failures=0 errors=0 skipped=0
$ ./gradlew :servicios:identidad:integrationTest -Paportaya.pruebas.rol=svc_identidad --continue
clases=61 tests=316 failures=48   (todos de prueba: clase A 30, clase B 18; ver barrido-identidad.md)
```

## No cubierto
- **CI no corrió** sobre esta rama en esta sesión: todo lo de arriba es local. La CI decide.
- Los `Arranque*Test` (contexto Spring entero) no pasan por el gestor del modo barrido: el arranque con el rol real no
  se ejercitó. El listener de Kafka nuevo no se levantó con un broker real.
- Los otros 12 esquemas con RLS no se ejercitaron con su rol (solo inventario y reproducción de los `DELETE`).
- CU-134 resolver y liberar con el rol real (comparten el método corregido, sin prueba propia).
- El 500 del controlador ante 42501 (se probó la capa de aplicación, no HTTP).
- B-06: sin prueba de contrato del productor, sin caída del dependido, sin traza distribuida.
- `canal_vinculado` de los operadores: nada de producción lo llena hoy (solo `sql/61_dev` y fixturas). Con eso, en un
  entorno real el aviso queda SUPRIMIDA ("correo no verificado") hasta que exista ese alta.
- Las 48 pruebas que fallan en modo barrido (clases A/B) no se reescribieron: el modo es opcional y la CI sigue como
  superusuario.

## Desvíos del plan
- B-03 no requirió cambio de producción: #556 ya lo cubría de forma transitiva; se entregó la prueba con rol real y el
  rojo "antes".
- Aparecieron H2.S1.M7–M10, H4.S1.M2–M6, H5.S1.M3 y H6 durante la ejecución (agregadas al plan con CA y DoD).
- Se tocaron fuera del alcance literal: `seeders/minimos/15-eventos-y-plantillas.json` y su SQL generado (A3), y
  `docs/CasosDeUso/CU-80 …` (A5). Ambos los exige B-06 y el gate de trazabilidad.
- Microtareas renombradas a tres capas (`Hx.S1.My`) para el candado del plan.
- Fallos intermedios propios, clasificados y corregidos: teléfonos sintéticos que generaban un correo repetido
  (TEST_BUG), `revelar` sin transacción en una prueba (TEST_BUG), plantilla > 300 caracteres (DATA), columna
  `id_evento` (TEST_BUG), semilla comprometida que rompía `CU80PlantillasTest` (TEST_BUG), piso de ramas 0,81 (casos del
  borde agregados).

## Riesgos residuales y deuda
- 5 `DELETE` sin GRANT en notificaciones (`EnvioRepositorio.java:150,168`), cumplimiento
  (`DeclaracionPepRepositorio.java:47`) y transparencia (`ReputacionRepositorio.java:192,198`): fallan con el rol real.
  Anotados para sus dueños; notificaciones queda en el alcance de esta rama pero B-04 pidió solo anotar fuera de identidad.
- CU-80 guarda el cuerpo renderizado en `bandeja_entrada.resumen VARCHAR(300)`: 3 plantillas del catálogo
  (`REG_RECLAMO_RECIBIDO_CORREO`, `REG_DESCARGO_HABILITADO_CORREO`, `REG_TARIFARIO_MODIFICADO_CORREO`) pasan de 300 y
  van a fallar con "value too long" cuando CU-80 las use.
- `ConsumirInvitacion` usa `Datos.comoSistema` para una lectura: merece revisión independiente.
- **R2-04 (corrige una afirmación falsa de la versión anterior de este reporte):** el consumidor de avisos NO reintenta indefinidamente. El `DefaultErrorHandler` de la plataforma (`plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/ConfiguracionMensajeria.java:62-64`: `ExponentialBackOff(1000, 2.0)`, `setMaxElapsedTime(10000)`, sin recuperador) reintenta ~10 s y después **descarta** el registro con un log: un aviso inválido o uno válido que falla siempre (catálogo sin sembrar, plantilla rota) **se pierde**, sin cola muerta. Brecha de PLATAFORMA (sin DLQ para ningún consumidor), no tocada: `plataforma/**` está fuera de alcance. Por lectura de la configuración; no ejercitado con broker.

## Decisiones y ambigüedades
- A1 (B-03 ya cubierto por #556) — resuelta con evidencia. Confirmar con la orquestadora.
- A2 (retiro del PUT) — no retirado por alcance. Confirmar con la orquestadora.
- A3 (semilla fuera del alcance literal) — tocada. Confirmar con la orquestadora.
- A4 (texto provisional de la plantilla, sembrada `APROBADA`) — confirmar con Pablo / producto.
- A5 (escenarios en CU-80) — confirmar con la orquestadora.
- `rol_permiso` (DELETE o vigencia) — `DECISION_REQUIRED`, Pablo.
- Idioma de CU-80 `es-BO`: decidido por coherencia con las 122 versiones sembradas.

## Corrección posterior a la integración (verificar_seguridad.py)
- La integración marcó `CU04TotpConRolRealTest.java:82/89` como "SQL concatenado" (prohibición 2 de `scripts/verificar_seguridad.py`): ya era parametrizado con `?`, pero partía el literal con `+`. Pasado a bloques de texto, sin concatenación.
- Rojo sin el arreglo de `FactorTotpRepositorio` / verde con él, en modo por defecto, y los 15 pasos del script de CI de EJEC-7 con exit 0 (`FALLOS: ninguno`): `evidencia/ci-pasos-y-seguridad.txt`.
