# Informe REV2 — revisión de `claude/mvp-ejec2-seguridad-rls` (77e073b9) contra `origin/dev`

> **SEGUNDA VUELTA (9cc186fc, 2026-12-02): APROBADO CON OBSERVACIONES.** Bloqueante 0 · Alta 2 abiertas (R2-02, R2-03, preexistentes, derivadas a B-08) · Media 1 abierta de plataforma (R2-04) · Baja 2 nuevas (R2-10, R2-11). Cerradas: R2-01, R2-05, R2-07, R2-09. Ver §9.
>
> Primera vuelta (77e073b9): APROBADO CON OBSERVACIONES. Bloqueante 0 · Alta 3 · Media 2 · Baja 4.
> Los 3 Alta son defectos **preexistentes** (no los introdujo la rama), pero dos tocan directamente lo que la rama
> declara cerrado: B-05 queda con un bypass de step-up vivo y B-06 no puede entregar un correo con el rol real.

- Fecha: 2026-12-02 · Revisora: sesión REV2 (orquestada por `session_01979NUjuGtxGjtpR6w8PLXu`)
- Método: todo reproducido en esta sesión. PostgreSQL 16 real (Testcontainers, `postgres:16` desde `mirror.gcr.io`,
  Ryuk apagado) + base `pg-jooq` en 5433 con `sql/aplicar.sql` de 77e073b9. Datos sintéticos de las fixturas.
  No se corrigió código de producto; los cambios temporales para el "rojo antes" se revirtieron con `git checkout HEAD`
  (`git status` limpio salvo esta carpeta tras cada uno).
- Peldaño alcanzado por esta revisión: `TESTED` (integración contra base real con los roles reales). Nada con broker
  Kafka real ni despliegue.

## 1. Veredicto por ítem del encargo

| # | Ítem | Veredicto | Evidencia |
|---|---|---|---|
| 1 | Diff vs alcance y desvíos | **PASS con observación** (R2-07) | §2 |
| 2 | Tests dirigidos + regresión identidad y notificaciones | **PASS** | `evidencia/regresion.txt`, `b04-cu134-rojo-antes.txt` |
| 3 | Los 48 fallos "de prueba" del barrido | **PASS** (13/48 muestreados, todos TEST_BUG / límite del modo) | `barrido-rev2-48.txt`, `muestra-48.txt` |
| 4a | ¿Cada test falla sin el arreglo? | **PASS** (5/5 correcciones con rojo reproducido) | `b03-…`, `b04-cu134-…`, `b04-correcciones-…`, `b06-cu80-…` |
| 4b | ¿`comoSistema` abre IDOR / saltea autorización por recurso? | **PASS** (sin contraejemplo) | §4.2 |
| 4c | ¿La CI protege las correcciones? | **FAIL** para TOTP y CU-69 (R2-05) | `b04-ci-no-protege.txt` |
| 5 | TOTP / `factor_mfa` | **PASS**: evita el DELETE, no pide GRANT; `factor_mfa` no es append-only (tiene UPDATE) | `grants.txt`, §4.3 |
| 6a | B-06 idempotencia por `event_id` | **PASS** | §4.4 |
| 6b | B-06 sin PII en logs/eventos | **PASS** | §4.4 |
| 6c | B-06 plantilla APROBADA provisional | **PASS condicionado** (R2-06) | §4.4 |
| 6d | B-06 operable de punta a punta con el rol real | **FAIL** (R2-02, preexistente) + R2-04 | `notificaciones-cola-envio-delete.txt` |
| 7 | B-05 llamadores | **PASS** la búsqueda (nadie llama el PUT) · **FAIL** la conclusión de riesgo (R2-01) | `b05-llamadores-rehecho.txt` |
| 8 | Palabras del reporte vs evidencia | **FAIL parcial** (R2-04 afirmación falsa; R2-09) | §5 |

## 2. Diff vs alcance (ítem 1)

`git diff --stat origin/dev...77e073b9`: 70 archivos, +2139/−92. Clasificación:

| Zona | Archivos | ¿En alcance IN del PLAN de EJEC2? |
|---|---|---|
| `servicios/identidad/src/main` (5 java) + `build.gradle.kts` | CU134×3, `EfectosDeMedida`, `ConsumirInvitacion`, `FactorTotpRepositorio` | Sí |
| `servicios/identidad/src/test` (35) | `TransaccionesDePrueba` + bases cambiadas al gestor; 3 pruebas nuevas | Sí. Revisadas las bases: solo cambian el gestor y las semillas a `comoDueno`; **ninguna aserción debilitada** (`CU08BajaYVencimientoTest` es reindentación; `CU134Test.criterio3` solo envuelve en transacción) |
| `servicios/notificaciones` (6 main + 3 test) | aviso, consumidor Kafka, `eventoPorTipo`, idioma CU-80, yml | Sí |
| `seeders/minimos/15-…json` + `sql/60_semillas/15-…sql` | +1 evento, +1 plantilla, +1 versión | Desvío A3, **declarado** |
| `docs/CasosDeUso/CU-08`, `CU-80` | escenarios AP-CU08-12 y aviso | CU-08 en IN; CU-80 = desvío A5, **declarado** |
| `docs/trabajo/2026-12-01-ejec2-…` | plan, reporte, evidencia | Sí |

`plataforma/`, `apps/`, `servicios/auditoria` y los demás servicios: sin cambios (verificado en el `--stat`).
Desvío **no declarado**: la ambigüedad A2 del PLAN promete "se deja el parche listo en `evidencia/`, sin aplicarlo";
no hay ningún parche en `evidencia/` (R2-07).

## 3. Reproducción de pruebas (ítem 2)

```text
$ ./gradlew :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --continue
EXIT=0
[test] clases=21 tests=155 failures=0 errors=0 skipped=0
[webTest] clases=35 tests=227 failures=0 errors=0 skipped=0
[integrationTest] clases=62 tests=318 failures=0 errors=0 skipped=0
$ ./gradlew :servicios:notificaciones:test :servicios:notificaciones:webTest :servicios:notificaciones:integrationTest --continue
EXIT=0
[test] clases=4 tests=31 failures=0 errors=0 skipped=0
[webTest] clases=9 tests=47 failures=0 errors=0 skipped=0
[integrationTest] clases=13 tests=80 failures=0 errors=0 skipped=0
$ ./gradlew :servicios:identidad:integrationTest -Paportaya.pruebas.rol=svc_identidad --continue
EXIT=1
[integrationTest] clases=62 tests=318 failures=48 errors=0 skipped=0
```

Coincide con el REPORTE (155/227/318 y 31/47/80). El barrido da 318 tests (el REPORTE dice 316: los 2 de
`CU08ListadoDelPersonalTest` entraron después) y **el mismo conjunto de 48 fallos**:
`diff <(cut -d'|' -f1,2 mío | sort) <(cut -d'|' -f1,2 barrido-3-despues.txt | sort)` → sin diferencias.

Dirigidos: `CU09RecuperacionConRolRealTest` 3/3, `CU134StepUpConRolRealTest` 3/3, `CU08ListadoDelPersonalTest` 2/2,
`CU80AvisoDeAccesoTest` 4/4, `CU80*` 21/21, barrido de `CU04TotpTest` 6/6 y `CU69AuditoriaDeIntentosTest` 4/4.

## 4. Análisis por corrección

### 4.1 "¿El test falla sin el arreglo?" (ítem 4a)

| Corrección | Sin el arreglo | Con el arreglo | Archivo |
|---|---|---|---|
| B-03 `ReglasDeGobierno.exigirStepUp` (1 línea a la forma previa a #556) | `CU09RecuperacionConRolRealTest` 3/3 FAILED, 8× `violates row-level security policy` | 3/3 PASS | `b03-cu09-rojo-antes.txt` |
| CU-134 revelar + decidir (4 archivos de `origin/dev`) | `CU134StepUpConRolRealTest` 3/3 FAILED, 42501 en `evidencia_step_up_consumida` | 3/3 PASS | `b04-cu134-rojo-antes.txt` |
| TOTP `FactorTotpRepositorio.iniciar` | barrido `CU04TotpTest` 5/6 FAILED (`delete from factor_mfa`) | 6/6 PASS | `b04-correcciones-con-y-sin-arreglo.txt` |
| CU-69 `ConsumirInvitacion` | barrido `CU69AuditoriaDeIntentosTest` 1/4 FAILED (`["CODIGO_INCORRECTO","VALIDO"]` sin `CANAL_NO_COINCIDE`) | 4/4 PASS | ídem |
| CU-80 idioma `es`→`es-BO` | `CU80AvisoDeAccesoTest` 2/4 FAILED | 4/4 PASS | `b06-cu80-idioma-rojo-antes.txt` |

Todas las correcciones tienen su rojo reproducido. **Pero** el rojo de TOTP y CU-69 solo aparece en modo barrido,
que la CI no corre: sin los arreglos, en el modo por defecto, ambas clases pasan 6/6 y 4/4 (`b04-ci-no-protege.txt`)
→ R2-05.

### 4.2 `Datos.comoSistema` en `ConsumirInvitacion` — búsqueda de contraejemplo (ítem 4b)

Amenaza: quien conoce `tokenId`+`grupoId` de una invitación ajena usa la lectura como sistema para canjearla, enumerar o
bloquearla. Lo que dice el código (`ConsumirInvitacion.java:53-118`) y la política
(`sql/40_reglas/restricciones.sql:1659-1663`):

- La política de `token_verificacion` ya dejaba ver la invitación a quien tiene el teléfono destino; el `comoSistema`
  solo amplía la visibilidad al **teléfono que no coincide**, y en ese caso lo único que se hace es el `INSERT` del
  intento `CANAL_NO_COINCIDE` (`:66-69`) y `Optional.empty()` — igual que "token inexistente" (`:63-65`). No hay oráculo
  en la respuesta.
- El canal ajeno **no** incrementa `intentos_fallidos` (eso solo ocurre en `CODIGO_INCORRECTO`, después del filtro de
  canal): un atacante no puede bloquear la invitación de la víctima.
- Las escrituras de consumo (`:105-112`) corren con el contexto de quien canjea (rol restaurado por `comoSistema`,
  `Datos.java:87`) y solo después de coincidir teléfono y hash.
- `app.usuario_id` no cambia; el `app.rol` se restaura también si el trabajo lanza (`Datos.java:78-85`).

Contraejemplo: **no encontrado**. Riesgo residual (Baja, no numerado): el `FOR UPDATE OF t,a` como sistema permite a
cualquiera con el enlace tomar el lock de la fila ajena durante su transacción (contención trivial, no denegación).

### 4.3 TOTP / `factor_mfa` (ítem 5)

`grants.txt`: `svc_identidad identidad.factor_mfa INSERT,SELECT,UPDATE`. El arreglo reemplaza el DELETE por un
`UPDATE … WHERE confirmado_en IS NULL RETURNING id` y no pide GRANT nuevo. `factor_mfa` no es una tabla append-only
del mayor/bitácora (regla 91.1.3 no aplica: tiene UPDATE concedido y lo usa `confirmar`). Busqué el efecto lateral de
reusar la fila: `ultimo_uso_en` (anti-replay de `VerificadorTotp.java:98`) solo se escribe al confirmar
(`FactorTotpRepositorio.java:44`), así que una fila pendiente nunca lo trae y no bloquea el primer código del secreto
nuevo. El id devuelto ahora es estable entre inicios: un `confirmar` con el id viejo usa el secreto nuevo, y un código
del secreto viejo falla (CU04TotpTest "código que no es de su enrolamiento" verde en barrido). PASS.

### 4.4 B-06 (ítem 6)

- **Idempotencia**: `Consumidos.registrar` es `INSERT … ON CONFLICT DO NOTHING` sobre `evento_consumido`
  (`plataforma/comun-mensajeria/.../Consumidos.java:25-31`), unicidad real en base, y además la clave
  `event_id:destinatario` por notificación. `CU80AvisoDeAccesoTest.elMismoAvisoDosVeces` con `svc_notificaciones`:
  DESPACHADO → DUPLICADO, 1 notificación por destinatario, 1 fila en `evento_consumido`. PASS. Observación: el
  duplicado se prueba dentro de la misma transacción; el control (índice único) cubre también el caso entre réplicas.
- **Contrato productor ↔ consumidor**: comparé `BitacoraDeCuenta.java:99-113` (identidad) con
  `ConsumidorDeAvisosDeAccesoKafka.leer` y `Aviso.deV1`: mismos campos (`version`="1", `eventoNotificable`, `canal`,
  `accion`, `afectadoId`, `destinatarios`) y las cabeceras `event_id`/`type`/`correlation_id` las pone
  `EnvelopeDeEvento.java:41-47`. Coinciden por lectura; **sin prueba de contrato del productor** (declarado).
- **PII**: la carga solo trae UUID y el código de acción; los mensajes de excepción del borde solo pueden contener el
  tipo, un UUID mal formado o el nombre de un campo; la plantilla no nombra al afectado ni lleva enlace; `accion` se
  restringe a `[A-Z][A-Z_]{0,59}` antes de renderizarse. Sin logs nuevos con datos de persona. PASS.
- **Plantilla APROBADA provisional**: `estado_aprobacion` es el estado de aprobación del proveedor y **todas** las 122
  plantillas previas del catálogo se siembran `APROBADA`; para CORREO no hay aprobación externa. Sembrarla así es
  coherente con el catálogo y necesario para que CU-80 la use. Es aceptable **solo como provisional** hasta que producto
  confirme el texto (A4): va en `seeders/minimos`, que llega a todos los entornos. Ver R2-06.
- **Operable de punta a punta**: no. El aviso se despacha por CU-80, pero el envío real es CU-83, que con
  `svc_notificaciones` falla (R2-02); y `canal_vinculado` de operadores no lo llena nada de producción (declarado).

## 5. Palabras del reporte vs evidencia (ítem 8)

| Afirmación del REPORTE | Evidencia | Juicio |
|---|---|---|
| "AVANCE 25/27 — 92,6 %" | `plan_status.py --path …/PLAN.md` → 25/27 (HECHO=25, BLOQUEADO=1, DESCARTADO=1) | Exacta |
| Peldaño `TESTED`, no `VERIFIED` | coincide con lo reproducido | Correcto |
| "4 PRODUCT_BUG corregidos" + B-03 sin cambio de producción | §4.1 | Correcto |
| "los 48 finales todos de prueba" | §6, muestra 13/48 | Correcto en la muestra |
| Citas archivo:línea de la tabla 90.6 | verificadas una por una (`ReglasDeGobierno.java:46`, `CU134ConsultarParticipante.java:142`, `EfectosDeMedida.java:192`, `FactorTotpRepositorio.java:65`, `ConsumirInvitacion.java:53`, `AvisoDeAccesoDeOperador.java:105,125`, `ConsumidorDeAvisosDeAccesoKafka.java:59`) | Exactas |
| "un aviso que siempre falla se reintenta sin fin: no hay cola muerta" | `ConfiguracionMensajeria.java:61-64`: `ExponentialBackOff(1000, 2.0)` con `maxElapsedTime=10000` en un `DefaultErrorHandler` sin recuperador → tras ~10 s el registro se **descarta** con un log | **Falsa** (R2-04): el riesgo real es la pérdida, no el reintento infinito |
| Primera línea: "Sin pruebas en rojo" | el barrido tiene 48 en rojo (modo opcional, declarado más abajo) | Ambigua (R2-09) |
| B-06 en COMPLETADO (H4.S1.M2–M6) | correcto como microtareas; pero el resultado observable del hito ("notificaciones consume el aviso") no llega al correo con el rol real | Ver R2-02 |

## 6. Los 48 fallos del barrido (ítem 3)

Muestra de 13 clases (≥10 pedidas), con el primer marco del fallo de **mi** corrida (`muestra-48.txt`):

| Clase · prueba | Dónde falla | Clasificación |
|---|---|---|
| `CU01Test.criterio3` | `rechazaLaBase(sqlSegundaCuenta…)` :65 — SQL crudo sin contexto | TEST_BUG (límite del modo) |
| `CU04Test.criterio2` | INSERT crudo en `nucleo_financiero.orden_retiro` :85-95 | TEST_BUG (otro esquema, sin GRANT) |
| `CU08Test.criterio5` | `rechazaLaBase(sqlSesion)` :100 tras la asignación que **sí** pasó por el caso de uso | TEST_BUG |
| `CU08Test.criterio6` (no muestreado en el XML, leído) | INSERT crudo en `asignacion_rol` | TEST_BUG |
| `CU08RechazosTest.rechazaRAUD01` | `DELETE FROM comun.bitacora_evento` :25 — lo corta el GRANT antes que el trigger | TEST_BUG (el control append-only sigue en pie) |
| `CU09RecuperacionDeAccesoTest.criterio10` | :38 = el `UPDATE` crudo; la aserción del caso de uso (:28) **pasó** | TEST_BUG |
| `CU134ApelacionTest.rechazaSegregacion…` | :181 = `rechazaLaBase(UPDATE expediente…)`; las aserciones AP-CU134-08/09 del caso de uso **pasaron** | TEST_BUG |
| `CU134EntregaRetenidaTest` | :93 `rechazaLaBase(UPDATE …)` | TEST_BUG |
| `CU04CuentaNoHabilitadaTest` | `UsuariosInternosRepositorio.desbloquear` llamado sin `conContexto` | TEST_BUG (prod: `GestionarUsuariosInternos.java:212` dentro de `conContexto`) |
| `FechaDeExpiracionRepositorioTest` | repositorio directo sin contexto → no ve el expediente | TEST_BUG (prod: `CU02ActualizarFechaExpiracion.java:30`) |
| `CU08CodigosDeRolVigentesTest` | `accesos.codigosDeRolesVigentes` sin contexto → lista vacía | TEST_BUG (prod con contexto: `EmitirAcceso.java:74`, `LecturaDeUsuariosInternos.java:74,96`; el operador es `BACKOFFICE` = privilegiado, `restricciones.sql:1554-1556`) |
| `CU09CuentaDeOperadorTest` | `EmisorDeInvitaciones.emitirYEnviar` llamado directo desde `BaseDeCuentaDeOperador.emitir:139` | TEST_BUG |
| `EvidenciaStepUpConsumidaRepositorioTest` / `UsuariosInternosRepositorioTest` | repositorio directo sin contexto (42501) | TEST_BUG |

Ninguno esconde un PRODUCT_BUG en la muestra. Límite honesto: para la clase B la ausencia de defecto en producción la
sostiene la lectura del llamador + las pruebas del caso de uso que pasan en barrido; `CU02ActualizarFechaExpiracion`
no tiene prueba de integración del caso de uso (solo webTest mockeado), así que ese camino concreto queda **No
cubierto** con el rol real.

## 7. Hallazgos

### R2-01 · Alta · preexistente, mantenido por B-05 DESCARTADO — el PUT deprecado asigna roles sin step-up
- Archivo: `servicios/identidad/src/main/java/bo/aportaya/identidad/web/UsuariosInternosController.java:88-97`,
  `GestionarUsuariosInternos.java:184-205`; contrato `identidad.yaml:1202-1231` y `EntradaAsignarRolesUsuarioInterno`
  (`:2974-2983`, sin `evidenciaMfa`).
- Qué pasa: el reemplazo GU-05 (`GobiernoDeAccesos.java:99,160`) exige `reglas.exigirStepUp`; el PUT deprecado, que hace
  lo mismo (asignar y quitar roles a otro operador), **no pide segundo factor**. "Nadie lo llama" habla de los clientes
  legítimos; un token robado con `USUARIOS_INTERNOS_GESTIONAR` o `ACCESOS_ADMINISTRAR` lo puede llamar sin MFA.
- Reproducción: `CU08BajaYVencimientoTest.reemplazoPorDiferencia` (verde en la regresión de arriba) cambia los roles de
  un operador con `gestion.asignarRoles(operador, entrada, como(otro))` sin ninguna evidencia step-up.
- Corrección sugerida: retirar el PUT (B-05 original, regenerando los catálogos en la sesión que tenga ese alcance) o,
  mientras tanto, responder 410/403 desde el controlador o exigir `exigirStepUp` (cambio de identidad, sin tocar `apps/`).
  B-05 no debería cerrarse como DESCARTADO con "nadie lo llama hoy" como justificación de riesgo.

### R2-02 · Alta · preexistente, en el alcance de EJEC2 — CU-83 hace DELETE en `cola_envio` sin GRANT: con el rol real el correo sale y la transacción se deshace
- Archivo: `servicios/notificaciones/.../infraestructura/EnvioRepositorio.java:150,168`, llamado en
  `CU83DespacharLote.java:98,109,131`.
- Reproducción (`notificaciones-cola-envio-delete.txt`): grants `svc_notificaciones` sobre `cola_envio` =
  `INSERT,SELECT,UPDATE`; `SET LOCAL ROLE svc_notificaciones; DELETE FROM notificaciones.cola_envio WHERE false` →
  `ERROR: permission denied for table cola_envio`.
- Impacto: en `CU83DespacharLote.ejecutar` el `adaptador.enviar` (`:102-103`) ocurre **antes** de `sacarDeLaCola`
  (`:109`) en la misma transacción. Con el rol real: el proveedor acepta, el DELETE falla, todo se deshace y el próximo
  lote **reenvía** el mismo mensaje → envíos duplicados sin fin (incluido el aviso de B-06). Y la rama sin proveedor
  (`:98`) nunca llega a cola muerta.
- El ejecutor lo registró como riesgo residual pero dejó B-06 como entregado sin conectar este defecto con su camino.
- Corrección sugerida: decidir GRANT DELETE sobre `cola_envio` (es una cola de trabajo, no un registro append-only) o
  marcar en vez de borrar; prueba de CU-83 con `SET LOCAL ROLE svc_notificaciones`. Hasta entonces B-06 no es operable.

### R2-03 · Alta · preexistente, BLOQUEADO `DECISION_REQUIRED` correctamente escalado — CU-135 no puede quitar permisos a un rol
- Archivo: `RolesPersonalizadosRepositorio.java:139-148` (`quitarPermisos` → `DELETE FROM identidad.rol_permiso`).
- Reproducción (`cu135-rol-permiso-delete.txt`): `permission denied for table rol_permiso` con `svc_identidad`.
- Impacto de seguridad: reducir privilegios de un rol personalizado falla (500) — no se puede revocar un permiso
  peligroso de un rol. Bien escalado a Pablo; se eleva la urgencia.

### R2-04 · Media · código nuevo — el consumidor del aviso descarta en silencio lo que falla, y el REPORTE afirma lo contrario
- Archivo: `ConsumidorDeAvisosDeAccesoKafka.java:42-45` + `plataforma/comun-mensajeria/.../ConfiguracionMensajeria.java:61-64`.
- Qué pasa: el `DefaultErrorHandler` de la plataforma usa `ExponentialBackOff(1000, 2.0)` con `maxElapsedTime=10000` y
  sin recuperador → agotada la espera (~4 intentos, ~10 s) el registro se **loguea y se salta**; el offset avanza. Un
  aviso inválido (v2, >50 destinatarios, sin `event_id`) o uno válido que falla siempre (catálogo sin sembrar, una
  plantilla rota) se **pierde**. CU-80 (escenario 6a) promete `cola_muerta` y aviso al equipo; el REPORTE dice
  "se reintenta sin fin".
- Reproducción: lectura de la configuración (no ejercitado con broker: `BLOCKED` sin Kafka en la sesión). Se reproduce
  con un `@EmbeddedKafka` publicando una carga v2 y verificando que el offset avanza sin fila en `evento_consumido`.
- Corrección sugerida: `DeadLetterPublishingRecoverer` (o persistir el rechazo en una tabla de eventos rechazados) para
  este consumidor, y corregir la frase del REPORTE.

### R2-05 · Media · cobertura — la CI no protege dos de las cuatro correcciones
- Evidencia (`b04-ci-no-protege.txt`): con `ConsumirInvitacion` y `FactorTotpRepositorio` de `origin/dev`, el modo por
  defecto (el de la CI) da `CU04TotpTest 6/6` y `CU69AuditoriaDeIntentosTest 4/4` verdes. Solo el modo barrido, que la
  CI no corre (`ci.yml:124` `testBarrido` es otra cosa: reglas estáticas), las pone en rojo.
- Corrección sugerida: una prueba dirigida con `SET LOCAL ROLE svc_identidad` para TOTP-iniciar-dos-veces y para el
  canje con canal ajeno (como ya se hizo para CU-09/CU-134), o correr el barrido de esas clases en CI.

### R2-06 · Baja — plantilla provisional sembrada como definitiva en `seeders/minimos`
- `seeders/minimos/15-eventos-y-plantillas.json` (versión con `vigente_desde 2026-01-01`, anterior a su redacción);
  texto no revisado por producto (A4). El cuerpo dice "si no lo reconocés, avisá al oficial de cumplimiento" y se envía
  también a los oficiales.
- Corrección sugerida: confirmar A4 antes de cualquier despliegue real; fecha de vigencia real; texto para el oficial.

### R2-07 · Baja — desvío no declarado: el parche de B-05 prometido en A2 no está
- `docs/trabajo/2026-12-01-ejec2-seguridad-rls/PLAN.md` A2: "se deja el parche listo en `evidencia/`"; `ls evidencia/`
  no tiene ningún parche. Declararlo en "Desvíos" o dejar el parche.

### R2-08 · Baja — notificaciones confía en la lista de destinatarios del evento (regla 98.6.3)
- `AvisoDeAccesoDeOperador.java:113-126` despacha a cualquier UUID de la carga (hasta 50). Quien pueda escribir en el
  tema `aportaya.identidad.aviso_de_acceso_solicitado` hace salir correos de "cambio de acceso" a cualquier usuario con
  correo verificado. Mitigado por el texto fijo y `accion` en lista blanca de caracteres. No verifiqué ACL del broker.
- Corrección sugerida: ACL de escritura del tema solo para identidad (y declararlo) o validar que el afectado sea
  operador.

### R2-09 · Baja — redacción del REPORTE
- Primera línea "Sin pruebas en rojo" con 48 en rojo en el barrido (opcional, declarado después). Escribir "suite de
  CI en verde; barrido opcional 48 en rojo, todos de prueba".

### Observaciones sin severidad (declaradas por el ejecutor, confirmadas)
- CU-134 resolver y liberar comparten `exigirSegundoFactor` corregido, sin prueba propia con el rol real.
- El 500 HTTP ante 42501 y los `Arranque*Test` no pasan por el modo barrido.
- Sin prueba de contrato del productor, sin caída del dependido, sin traza distribuida (regla 98.8.2/4/5).

## 8. No cubierto por esta revisión
- Nada con Kafka real (R2-04 por lectura de la configuración, no ejercitado).
- No corrí la CI de GitHub ni los gates de formato/cobertura (`spotlessCheck`, piso de ramas); solo las suites.
- De los 48, 35 no se muestrearon individualmente (mismo conjunto exacto que el del ejecutor).
- No revisé los 12 esquemas restantes con RLS más allá de los DELETE ya listados.

## 9. Segunda vuelta — `claude/mvp-ejec2-seguridad-rls` @ 9cc186fc (desde 77e073b9)

Commits revisados: `58f79aee` (R2-01), `ee4283bf` (R2-05), `9cc186fc` (REPORTE, parche B-05, observaciones).
`git diff --stat 77e073b9 9cc186fc`: 13 archivos. Código de producto: solo `UsuariosInternosController.java` y
`identidad.yaml`. Además: dos pruebas nuevas de integración, la webTest del controlador, Postman regenerado, CU-08,
PLAN, REPORTE y evidencia. Nada fuera del alcance de EJEC2.

### 9.1 Reproducción

```text
$ ./gradlew :servicios:identidad:test :servicios:identidad:webTest :servicios:identidad:integrationTest --continue
EXIT=0
[test] clases=21 tests=155 failures=0 errors=0 skipped=0
[webTest] clases=35 tests=228 failures=0 errors=0 skipped=0
[integrationTest] clases=64 tests=321 failures=0 errors=0 skipped=0
$ ./gradlew :servicios:notificaciones:test :servicios:notificaciones:webTest :servicios:notificaciones:integrationTest --continue
EXIT=0
[test] clases=4 tests=31 failures=0 errors=0 skipped=0
[webTest] clases=9 tests=47 failures=0 errors=0 skipped=0
[integrationTest] clases=13 tests=80 failures=0 errors=0 skipped=0
$ python3 scripts/generar_postman.py && git diff --exit-code --stat -- postman/                          → EXIT=0
$ python3 scripts/generar_catalogo_operaciones.py && git diff --exit-code --stat -- <3 catálogos ci.yml:286-296> → EXIT=0
```
(`evidencia/segunda-vuelta/regresion-2.txt`, `gates-generados.txt`). Coincide con el REPORTE corregido (155/228/321).

### 9.2 Veredicto por hallazgo

| ID | Antes | Ahora | Evidencia |
|---|---|---|---|
| R2-01 Alta | FAIL | **CERRADO (PASS)** | §9.3 · `segunda-vuelta/r2-dirigidos.txt` |
| R2-02 Alta | abierto | **ABIERTO** (fuera: B-08, EJEC-9) | sin cambio |
| R2-03 Alta | abierto | **ABIERTO** (fuera: B-08, EJEC-9) | sin cambio |
| R2-04 Media | FAIL (afirmación falsa) | **REPORTE corregido (PASS)**; falta de DLQ en la plataforma **ABIERTA** | diff del REPORTE |
| R2-05 Media | FAIL | **CERRADO (PASS)** | §9.4 · `segunda-vuelta/r2-05-rojo.txt` |
| R2-06 Baja | abierto | **Registrado**; espera confirmación de producto (A4) | REPORTE |
| R2-07 Baja | FAIL | **CERRADO**: el parche existe y se aplica limpio | `segunda-vuelta/b05-parche-check.txt` |
| R2-08 Baja | abierto | **Registrado** (ACL del tema pendiente) | REPORTE |
| R2-09 Baja | FAIL | **CERRADO**: la primera línea ya dice "CI verde; barrido opcional 48 en rojo" | REPORTE:3 |

### 9.3 R2-01: ¿410 es correcto para un contrato deprecado? (regla 96.4)

- **No ejecuta el caso de uso.** `UsuariosInternosController.java:100-109` (9cc186fc): el método solo lanza `OperacionRetirada`.
  `GestionarUsuariosInternos.asignarRoles` ya no tiene llamador de producción: `grep` encuentra solo pruebas.
  `UsuariosInternosControllerWebTest.asignarRolesRetirada` comprueba 410 y `AP-CU08-16` con cada uno de los dos permisos,
  y además `verifyNoInteractions(casoDeUso)`.
- **401/403/410.** Sin token → 401 y sin permiso → 403, los dos con `verifyNoInteractions`
  (`asignarRolesSinPermiso`). Con permiso → 410. Así un anónimo no puede saber que la ruta existió. webTest 11/11 verde.
- **Contrato.** El código de error es estable y está documentado (`AP-CU08-16` en CU-08 y en el OpenAPI, respuesta
  `Retirada` reutilizable). Que la operación estaba deprecada se anunciaba desde 2026-11-24. No hay consumidores
  (búsqueda rehecha en la primera vuelta). Postman y catálogos regenerados sin divergencia. Para retirar por seguridad
  una operación deprecada y sin consumidores, devolver 410 con un código estable es correcto: el cambio va
  versionado en el documento, no rompe a nadie en silencio, y deja de ser posible cambiar roles sin step-up.
- **Observación R2-10 (Baja, nueva):** el OpenAPI sigue declarando `200 Roles actualizados` y `422 AP-CU08-08`, que ya
  no pueden ocurrir (`identidad.yaml:1230-1237` en 9cc186fc). El contrato publicado promete una respuesta imposible y la colección
  de humo la acepta (`esperadas = [200, 410, 422]`). Lo justifican con la "compatibilidad de los catálogos". Se
  arregla aplicando el parche de retiro completo de B-05 (que ya pasa `git apply --check`), o quitando el 200/422 del
  YAML y regenerando.
- **Observación R2-11 (Baja, nueva):** `GestionarUsuariosInternos.asignarRoles`, `UsuariosInternosRepositorio.asignarRoles`
  y `RotacionDeRolesInternos` siguen vivos como código muerto (un camino para cambiar roles sin step-up, al alcance de
  cualquiera que los vuelva a conectar). Los elimina el mismo parche. Mientras no se aplique, siguen cubiertos por
  pruebas (`CU08BajaYVencimientoTest.reemplazoPorDiferencia`).

### 9.4 R2-05: la CI ahora protege TOTP y CU-69

Con el arreglo (9cc186fc), modo por defecto (el de la CI):
```text
$ ./gradlew :servicios:identidad:integrationTest --tests "*CU04TotpConRolRealTest" --tests "*CU69CanjeConRolRealTest"
EXIT=0
  CU04TotpConRolRealTest 1 fail 0 err 0
  CU69CanjeConRolRealTest 2 fail 0 err 0
```
Sin el arreglo (`ConsumirInvitacion` y `FactorTotpRepositorio` de `origin/dev`, cambio temporal y revertido), en el
mismo modo:
```text
EXIT=1
  CU04TotpConRolRealTest 1 fail 1 err 0
    X rls: con el rol real, iniciar el TOTP dos veces … | DataAccessException: SQL [delete from "identidad"."factor_mfa" …
  CU69CanjeConRolRealTest 2 fail 1 err 0
    X rls: con el rol real, el intento de canjear la invitacion de otra pers | Expecting actual: [] to contain exactly ["CANAL_NO_COINCIDE"]
```
Cada prueba hace `SET LOCAL ROLE svc_identidad` dentro de su transacción y no depende del modo barrido. La de TOTP
además confirma que el código del secreto viejo se rechaza (AP-CU04-04) y que el nuevo confirma. CU-69 incluye el caso
del destinatario legítimo (VALIDO). **CERRADO.**

### 9.5 Lo que sigue abierto
- **R2-02 / R2-03 (Alta, preexistentes):** fuera de esta rama, las toma EJEC-9 en B-08. Mientras no se cierren, B-06
  no entrega correos con el rol real y CU-135 no puede quitar permisos.
- **R2-04 (Media, plataforma):** no hay cola muerta en `ConfiguracionMensajeria`; un aviso que falla se pierde a los
  ~10 s. El REPORTE ya no afirma lo contrario.
- **R2-06 / R2-08 / R2-10 / R2-11 (Baja).**

### 9.6 No cubierto en la segunda vuelta
- No ejercité el 410 por HTTP contra la aplicación levantada: solo webTest (MockMvc con la configuración web real del
  servicio). Kafka real y la CI de GitHub siguen sin correr.
