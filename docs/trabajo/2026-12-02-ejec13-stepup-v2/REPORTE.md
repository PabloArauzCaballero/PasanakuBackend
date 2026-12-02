# Reporte — EJEC-13 · `identidad` emite la evidencia step-up v2 (atada al acto)

> **AVANCE: 10 / 10 — 100 %.**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec13-stepup-v2` (sin PR)
- Contrato implementado: `docs/auditoria-produccion/contratos/step-up-jwt.md §v2`, tal como está en
  `origin/claude/mvp-ejec10-entregas-stepup` @ `ced6d9ea` (la rama de EJEC-10, en revisión; ese doc **no** se editó).
- Peldaño de evidencia alcanzado: **`TESTED`** para `identidad` (regresión completa de identidad en verde + CI de
  bóveda/contratos en verde). **No** es `VERIFIED` del camino del dinero: la prueba de contrato corre contra una
  **copia** de los verificadores de EJEC-10 (doble declarado, regla 65), no contra `entregas`/`nucleo-financiero`
  desplegados.

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `EmisorDeAcceso.emitirEvidencia` con atadura: `aud` = servicio del acto, claims `acto`, `recurso`, `monto` (cadena exacta), `moneda`; sin atadura emite la v1 de siempre | `gradlew :servicios:identidad:test --tests "*StepUp*"` | PASS — `StepUpV2Test` 7/7, `StepUpTest` 5/5 · `evidencia/h1-dirigidos.txt` |
| H1.S1.M2 | `AtaduraDeEvidencia.de` (dominio): todo-o-nada, solo `ADMIN`, acto↔audiencia, recurso UUID canónico, monto `^\d{1,12}\.\d{2}$`, moneda del catálogo `Moneda`; si no → 422 `AP-CU04-12`. La atadura viaja con el desafío y no se puede cambiar entre abrir y verificar | ídem | PASS — `ataduraIncoherente`, `valoresMalFormados`, `elCasoDeUsoExigeAdmin` |
| H1.S1.M3 | Guarda de arranque: `aportaya.mfa.vigencia-evidencia` debe ser `0 < v ≤ PT5M` (contrato) | ídem | PASS — `vigenciaDelContrato` (PT5M arranca; PT5M1S, 0, −1 s, PT6M no) |
| H1.S1.M4 | El consumidor propio de identidad (gobierno CU-08/CU-134) rechaza una evidencia con `acto` (atada a un acto de núcleo/entregas): un MFA ya no sirve para aprobar un retiro **y** cambiar un rol | `--tests "*EvidenciaDeStepUpJwt*"` | PASS — `EvidenciaDeStepUpJwtTest.invalidas` (4/4 en la clase) |
| H1.S2.M1 | OpenAPI `identidad` **1.0.0 → 1.1.0** (aditivo): `EntradaDesafioDeStepUp` + `audiencia`, `acto`, `recurso`, `monto`, `moneda` opcionales; 422 `AP-CU04-12` documentado. CU-04 de la bóveda: error `ATADURA_INVALIDA` + criterio Gherkin con su prueba (`CU04StepUpAtadoTest`) | `gradlew :servicios:identidad:compileTestJava` · `verificar_criterios.py` | exit 0 · "Sin divergencias entre la boveda y el codigo." |
| H1.S2.M2 | `SesionesController` pasa la atadura tal cual; sin atadura llama a la sobrecarga v1 (camino v1 intacto) | `gradlew :servicios:identidad:webTest --tests "*SesionesStepUp*"` | PASS — `SesionesStepUpV2WebTest` 3/3 (201 + captor, 400 ×4, 422 ×2), `SesionesStepUpWebTest` 6/6 sin cambios |
| H1.S3.M1 | Prueba de contrato del productor: evidencia del `CU04StepUp` real, firmada por el `EmisorDeAcceso` real, decodificada con **su JWKS público** y validada por la copia de referencia de los verificadores de EJEC-10 | `--tests "*StepUp*"` | PASS — `StepUpV2ContratoConsumidoresTest` 10/10 |
| H1.S4.M1 | Regresión de identidad | `gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue` | BUILD SUCCESSFUL — test 172 · webTest 231 · integrationTest 324 · 0 fallos · spotless + cobertura OK · `evidencia/h1-regresion-identidad.txt` |
| H1.S4.M2 | CI de bóveda y contratos sobre el árbol commiteado | `bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh` | 15/15 `exit=0`, **FALLOS: ninguno** · `evidencia/h1-ci-pasos.txt` |
| H1.S4.M3 | Reporte, push a la rama y aviso a la orquestadora | `git push -u origin claude/mvp-ejec13-stepup-v2` | ver mensaje de cierre |

### Matriz de la prueba de contrato (`StepUpV2ContratoConsumidoresTest`)

| Caso | Nivel | Consumidor | Resultado observado |
|---|---|---|---|
| `AUTORIZAR_ENTREGA` y `EMITIR_DESEMBOLSO` de su entrega por 1500.00 BOB | correcto | entregas | acepta |
| `APROBAR_RETIRO` y `RECHAZAR_RETIRO` de su orden por 250.75 USD | correcto | núcleo | acepta |
| Neto `0.00`; firmado `1500.00` vs leído `1500.0` | límite | entregas | acepta (compara con `compareTo`) |
| Otro usuario · otro recurso · **1500.01** · USD · otro acto | inválido | entregas | rechaza los 5; la buena sigue valiendo |
| Evidencia de entregas en núcleo, y de núcleo en entregas | inválido | ambos | rechaza |
| Reusada: mismo `jti` dos veces (almacén del consumidor = `Set` con contrato `ON CONFLICT DO NOTHING`); mismo desafío verificado dos veces | inválido | entregas / identidad | 2.º consumo `false`; 2.ª verificación `ErrorDeNegocio` |
| Vencida (vigencia 1 s, espera por condición `now > exp`) | inválido | entregas | rechaza |
| Sin factor enrolado (`AP-CU04-06`); código errado | inválido | identidad | no hay desafío / no hay evidencia |
| Evidencia v1 (sin atadura) | inválido | ambos | rechaza (falla cerrado, como pide B-56) |
| Firmada con otra clave | inválido | entregas | no decodifica |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| — (fuera del plan) | — | Verificación contra `entregas` y `nucleo-financiero` **reales** (servicios levantados, JWKS por HTTP, base real del consumidor): cuando EJEC-10 esté integrado en la rama común. Depende de la orquestadora / revisión de EJEC-10. |

## Evidencia

- `evidencia/h1-dirigidos.txt` — tests dirigidos (unit + web), con la lista de casos.
- `evidencia/h1-regresion-identidad.txt` — regresión completa de identidad, conteos JUnit por suite.
- `evidencia/h1-ci-pasos.txt` — `ci_pasos.sh` completo.

```text
$ ./gradlew :servicios:identidad:check :servicios:identidad:integrationTest --rerun-tasks --continue
BUILD SUCCESSFUL in 1m 51s
test: clases=23 tests=172 skipped=0 failures=0 errors=0
webTest: clases=36 tests=231 skipped=0 failures=0 errors=0
integrationTest: clases=66 tests=324 skipped=0 failures=0 errors=0

$ bash docs/trabajo/2026-12-01-ejec7-importe-con-moneda/evidencia/ci_pasos.sh
... (15 pasos, todos exit=0)
FALLOS: ninguno
```

Entorno local de la corrida (contenedor de la sesión): PostgreSQL 16 en `127.0.0.1:5433` con `sql/aplicar.sql`
aplicado (exit 0) para `generateJooq`, y `dockerd` levantado para Testcontainers de `integrationTest`. Datos
sintéticos (UUID aleatorios, montos inventados para prueba); ningún dato de persona.

### Regla 91.6 (dinero) — cómo aplica a este cambio
`identidad` **no** genera asientos ni mueve fondos: firma una prueba de MFA atada a un monto que el consumidor lee de
su mayor. Por eso: (1) asientos — no aplica, ninguno; (2) idempotencia — el desafío es de un solo uso y cada
evidencia tiene `jti` nuevo (`jtiNuevoPorEvidencia`, `reusada`); el consumo único del `jti` es del consumidor (contrato);
(3) cuadre — no aplica; (4) reversa — no aplica; (5) redondeo — **no hay redondeo**: el monto viaja como cadena
exacta con dos decimales y un valor con 1 o 3 decimales se rechaza (`valoresMalFormados`), nunca se redondea.

### Regla 90.6 (seguridad)
- Amenaza: (a) reuso de una evidencia para otro acto/recurso/monto o en otro servicio; (b) atadura a medias leída
  como v1; (c) vigencia larga por configuración; (d) el mismo MFA usado en núcleo y en el gobierno de identidad.
- Control: (a) `EmisorDeAcceso.emitirEvidencia` + `AtaduraDeEvidencia` (audiencia por acto); (b) `AtaduraDeEvidencia.de`
  todo-o-nada; (c) guarda en el constructor de `CU04StepUp`; (d) `EvidenciaDeStepUpJwt` (identidad) rechaza `acto`.
- Tests: matriz de arriba + `EvidenciaDeStepUpJwtTest.invalidas` + `SesionesStepUpWebTest` (401 sin sesión, 403 otro rol).
- Riesgo residual: ver abajo.
- La evidencia nunca se loguea; ninguna línea nueva escribe el JWT, el monto ni el recurso en bitácora.

## No cubierto

- **Consumidores reales**: la prueba de contrato usa una copia del código de EJEC-10 @ `ced6d9ea`; si EJEC-10 cambia
  su verificador en revisión, la copia queda vieja (está marcada con el SHA). No se ejercitó entregas/núcleo
  arrancados, ni el JWKS servido por HTTP, ni el consumo del `jti` en sus tablas reales.
- **Prueba de caída del dependido / traza con `correlationId`** (regla 98.8): no aplica a la emisión (identidad no
  llama a nadie; los consumidores validan offline con el JWKS). No se ejercitó.
- **Front (portal de backoffice)**: todavía no manda los campos v2; nada se cambió ahí (fuera de alcance).
- El `Idempotency-Key` de `POST /sesiones/desafios` sigue sin efecto (comportamiento previo, no tocado).

## Desvíos del plan

1. **Reformateo de `CU135QuitarPermisoRolRealTest.java`** (1 línea, solo formato, por `spotlessApply`): no estaba en
   el plan. Es una violación **preexistente** en la base que hace fallar `spotlessJavaCheck` → `check` de identidad
   (reproducido: con el archivo original, `BUILD FAILED … had format violations`). Se mantuvo para que la regresión
   pase; está dentro de `servicios/identidad/**`.
2. **Archivos generados fuera de `servicios/identidad`**: `postman/coleccion|humo/identidad*.json`,
   `servicios/auditoria/.../catalogo-operaciones.json` y `apps/backoffice/.../operaciones.json` cambiaron **solo por
   los generadores** (`generar_postman.py`, `generar_catalogo_operaciones.py`) a partir del OpenAPI de identidad; el CI
   exige que no diverjan. Ninguno se editó a mano.
3. **`docs/CasosDeUso/CU-04 …md`** (doc propio de identidad en la bóveda): un error y un criterio nuevos; el gate
   `verificar_criterios.py` exige que cada criterio tenga su prueba → se agregó `CU04StepUpAtadoTest`.

## Riesgos residuales y deuda

- **Desafíos en memoria** (heredado, ya anotado en `CU04StepUp`): con más de una réplica de identidad, un desafío
  abierto en A no se verifica en B. El "un solo uso" del desafío vale por réplica; el del `jti`, en cada consumidor.
- **No hay registro de evidencias emitidas en identidad** (A1): no se puede auditar desde identidad qué evidencia v2
  se emitió para qué acto. Agregarlo exige tabla en `sql/` (fuera de alcance). Ver ambigüedad A1.
- La evidencia v1 `ADMIN` que consume el propio gobierno de identidad sigue llevando `aud=aportaya-nucleo-financiero`
  (por omisión de configuración); ya no sirve en núcleo (que exige `acto`) ni en entregas (otra `aud`), pero lo
  limpio sería una audiencia `aportaya-identidad` propia — requiere cambio coordinado con el portal.

## Decisiones y ambigüedades

| # | Decisión / supuesto | A quién confirmar |
|---|---|---|
| A1 | "Registro anti-replay": identidad garantiza desafío de un solo uso y `jti` nuevo; el consumo único del `jti` queda en cada consumidor, como dice el contrato. Sin tabla nueva en identidad. | Orquestadora / Pablo |
| A2 | Monto con exactamente dos decimales, sin signo, ≤ 12 dígitos enteros (`DECIMAL(14,2)`); neto `0.00` admitido. | Dueño de entregas (EJEC-10) |
| A3 | Acto↔audiencia fijo según la tabla del §v2; la atadura exige `proposito=ADMIN`. | Dueño del contrato |
| A4 | Vigencia de la evidencia acotada a `(0, PT5M]` al arrancar; se mantiene la misma clave de configuración. | — |
| A5 | El estado del §v2 en `step-up-jwt.md` sigue diciendo "PROPUESTA … identidad todavía emite v1": el doc vive en la rama de EJEC-10 y no se tocó. Tras integrar ambas ramas, su dueño debería pasarlo a "implementado en identidad 1.1.0". | Orquestadora |

### Observaciones sobre el contrato de EJEC-10 (reportadas, no corregidas)

- No encontré defectos que rompan la interoperabilidad: los dos verificadores aceptan exactamente lo que identidad
  emite y rechazan toda la matriz negativa.
- El §v2 no fija el **formato** del `monto` (los consumidores comparan con `BigDecimal.compareTo`, así que `1500.0`
  y `1500.00` son iguales); identidad lo fija en dos decimales. Conviene escribirlo en el contrato.
- El §v2 no dice que **el gobierno de identidad** deba rechazar una evidencia atada; sin eso el reuso cruzado seguía
  abierto del lado de identidad. Quedó cerrado acá (H1.S1.M4); conviene agregarlo a la tabla de rechazos.
- `entregas` toma su audiencia de `aportaya.step-up.audiencia` (por omisión `aportaya-entregas`): una mala
  configuración que la iguale a la de núcleo reabriría el reuso entre esos dos servicios. Sugerencia: fijarla como
  constante, igual que núcleo.

## Cierre de procesos

PostgreSQL local (5433) y `dockerd` levantados para la sesión se detienen al cerrar (ver mensaje de cierre).

## Nota sobre el candado `blocker_gate.py` (regla 65)

Al cerrar, el candado marca 15 microtareas `EN CURSO` en `docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md`
(H2.S1.M1, M3, M5, …). Ese plan es de la **orquestadora** y lo actualizan otras sesiones: está fuera del alcance de
EJEC-13 y no se editó, para no pisar su estado. El plan de EJEC-13 no tiene ninguna microtarea `BLOQUEADO` ni
`EN CURSO`. Su única dependencia externa, los verificadores de EJEC-10, quedó cerrada contra un doble declarado y
probada en los tres niveles (§ Matriz de la prueba de contrato).
