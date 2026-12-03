# Plan — EJEC19 · P-16: abrir el periodo N con cuotas del N-1 impagas

- Fecha: 2026-12-03 · Repos afectados: PasanakuBackend · Rama: `claude/mvp-ejec19-p16-periodo-con-impagas`
  (desde `origin/claude/nice-mayer-29szbv` `85c3d8e1f`)
- Predecesor: EJEC8 (`docs/trabajo/2026-12-01-ejec8-apertura-periodo/`), REV-8 R8-04 (`origin/claude/mvp-rev8-apertura-periodo`,
  `docs/trabajo/2026-12-01-rev8-apertura-periodo/INFORME.md:175`).
- Decisión de Pablo **P-16** (2026-12-03): «se puede abrir el periodo N con cuotas del N-1 impagas; la cuota impaga pasa a
  EN_MORA y sigue el debido proceso».
- Resultado observable: cuando `aportes` recibe `grupos.periodo_abierto` del periodo N, en la MISMA transacción que genera
  las cuotas de N, cada cuota `APORTE_PERIODICO` de un periodo anterior del grupo, con la gracia vencida y todavía
  `PENDIENTE`/`PAGADO_PARCIAL`, pasa a `EN_MORA` una sola vez, deja rastro en `comun.bitacora_evento` y publica por outbox
  `aportes.cuota_en_mora` (el insumo del expediente de CU-25, con origen `AUTOMATICO_VENCIMIENTO`). No toca importes ni el mayor.
- Kill-test: abrir el periodo 2 de un grupo con una cuota del periodo 1 vencida e impaga y consultar
  `SELECT estado FROM aportes.obligacion_aporte WHERE id = <cuota1>`: si dice `PENDIENTE`, no está hecho.

## Hallazgos (descubrimiento, fase 1)

- **La apertura NO vive en `aportes`**: el `UPDATE grupos.periodo → ABIERTO` es de `servicios/grupos`
  (`AperturaDePeriodos` + `CalendarioDelGrupoRepositorio`), que publica `grupos.periodo_abierto` por outbox. `grupos` no
  conoce cuotas ni pagos (98.1), así que hoy abre N sin mirar N-1 (R8-04, evidencia `v5-n-1-impago.txt` de REV-8). P-16 dice
  que eso es correcto: **no hay cambio en `grupos`**.
- En `aportes` el evento lo consume `ConsumidorDePeriodoAbiertoKafka` → `CU21AbrirCuotaDelPeriodo.procesar` (marca
  `evento_consumido` + `GenerarObligacionesDelPeriodo.generarDesde` en una transacción).
- **Nadie escribe `EN_MORA` por vencimiento hoy**: solo CU-14 y la compensación (`SaldoDeLaObligacion.estadoSegunSaldo`)
  ponen `EN_MORA` al revertir un pago. `RecargosDeMoraDiarios` genera recargos sobre `PENDIENTE/PAGADO_PARCIAL/EN_MORA`
  vencidas pero **no cambia el estado** de la cuota. Definición de «vencida» del código: `fecha_fin_gracia < reloj.hoy()`
  (`CU14RevertirAporte.java:166`, `ObligacionRepositorio.vencidasSinRecargo`).
- **El expediente vive en `garantia`** (`CU25DeclararIncumplimiento`, `POST` con `@Permiso("GRUPO_ADMINISTRAR")`): nace
  `NOTIFICADO` con su plazo de descargo (`PlazoDeDescargo`), exige evidencia, un expediente por obligación (idempotente por
  `obligacionId`). El catálogo `origen_deteccion` ya admite `AUTOMATICO_VENCIMIENTO`
  (`sql/10_tablas/08_garantia_incumplimiento/registro_incumplimiento.sql:41`). No existe consumidor automático en `garantia`;
  `aportes` no puede escribir la base de `garantia` (98.1). El mecanismo existente para «alimentar» el expediente es: el
  estado `EN_MORA` visible (`EstadoDelParticipanteRepositorio`, `obligaciones_en_mora`) + un hecho publicado por outbox.
- Rastro: `AuditoriaRepositorio.registrar` sobre `comun.bitacora_evento` (patrón de CU-14, actor `SISTEMA`).

## Alcance

- IN: `servicios/aportes` — `CU21AbrirCuotaDelPeriodo` (llamada), clases nuevas `MoraDeCuotasVencidas` (aplicación) y
  `MoraAlAbrirRepositorio` (UPDATE con precondición; separado de `ObligacionRepositorio` por el barrido de 300 líneas),
  los criterios gherkin de `docs/CasosDeUso/CU-21 …md`, tests de integración nuevos, README de `aportes` (evento nuevo), este
  directorio.
- OUT: `servicios/grupos` (sin cambio: P-16 dice que la apertura procede), `servicios/garantia` (consumidor automático del
  expediente: ver ambigüedad A1), infraestructura/pasarela (EJEC-18), `sql/**` (no hace falta columna nueva), importes, mayor,
  recargos, el endpoint de operaciones `POST /aportes/periodos/{id}/obligaciones` (no es «la apertura»; ver A3).
- **Sin endpoint nuevo** (nada para la sesión de Kong).
- Ambigüedades registradas:
  - **A1 (DECISION_REQUIRED, Pablo)**: ¿el expediente CU-25 se abre SOLO (consumidor en `garantia` con actor sistema y
    origen `AUTOMATICO_VENCIMIENTO`) o lo declara el organizador con su evidencia? 91.4 dice «el sistema no castiga solo» y
    CU-25 exige evidencia y un `usuarioId` que `aportes` no tiene (solo `participanteId`). Supuesto: `aportes` publica
    `aportes.cuota_en_mora` (contrato listo para el consumidor) y no se crea nada en `garantia`.
  - **A2 (supuesto)**: «cuotas del N-1» se implementa como «cuotas `APORTE_PERIODICO` del grupo de periodos distintos de N con
    vencimiento anterior al de N y gracia vencida». Cubre N-1 y también una N-2 que hubiera quedado `PENDIENTE`. Confirmar con
    Pablo si debe ser solo N-1.
  - **A3 (supuesto)**: una cuota del N-1 cuya gracia todavía NO venció al abrir N queda `PENDIENTE` (no está vencida). Nadie
    la pasa a `EN_MORA` después: no hay trabajo de vencimiento. Se registra como deuda, no se construye.
  - **A4**: grupo `CONFORMADO` sin turnos: `grupos` decide si emite el evento; `aportes` no ve el estado del grupo. Se anota qué
    pasa con un test del lado de `aportes`.

## H1 — P-16: la apertura de N pasa a EN_MORA las cuotas anteriores vencidas e impagas
**CA:** Dado un grupo con cuotas del periodo 1 vencidas e impagas, cuando `aportes` procesa la apertura del periodo 2,
entonces las cuotas de 2 se generan, cada cuota impaga vencida de 1 queda `EN_MORA` con una fila de bitácora y un
`aportes.cuota_en_mora`, las pagadas no cambian, y repetir o reintentar la apertura (o dos a la vez) no duplica nada.
**DoD:** dirigidos verdes contra Postgres real con `svc_aportes`; regresión `aportes` (test, integrationTest, webTest,
testBarrido, check) verde; `sql/aplicar.sql` ×2 exit 0; `ci_pasos.sh` 15/15; `git merge-tree` limpio contra nice-mayer.
**Estado:** A MEDIAS — 8/8 microtareas HECHO a nivel TESTED; falta el ejercicio en el stack real (Kafka) y el consumidor del expediente (A1, DECISION_REQUIRED)

### H1.S1 — Descubrimiento con test (comportamiento de hoy)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Test `CU21P16PeriodoConImpagasTest.impagaVencidaPasaAEnMora` (el filtro de `integrationTest` exige `CU*Test`) en HEAD sin cambio | En HEAD la cuota impaga vencida de 1 sigue `PENDIENTE` tras abrir 2 (rojo) | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` → FAILED con `PENDIENTE` (`evidencia/m1-rojo.txt`) | HECHO (expected "EN_MORA" but was "PENDIENTE") |

### H1.S2 — Implementación
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `ObligacionRepositorio.pasarAMoraLasVencidas` (UPDATE … WHERE estado IN (PENDIENTE,PAGADO_PARCIAL) AND gracia < hoy … RETURNING) + `MoraDeCuotasVencidas` (bitácora + outbox; `Salida` suma `enMora`) + llamada en `CU21AbrirCuotaDelPeriodo.procesar` | Compila y el test de M1 pasa | `./gradlew :servicios:aportes:integrationTest --tests '*P16*' --tests '*CU21CuotaDelPeriodo*'` → BUILD SUCCESSFUL | HECHO (`evidencia/dirigidos-1.txt`: P16 11/11, CU21CuotaDelPeriodo 5/5) |

### H1.S3 — Tests de los casos pedidos (tres niveles)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Casos: todos al día · una impaga · todas impagas · parcial · gracia no vencida (límite) · reintento mismo evento · reapertura con otro event_id · dos aperturas concurrentes · grupo sin turnos/periodo inválido | Todos verdes; cada uno afirma estado, bitácora y eventos `cuota_en_mora` | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` → BUILD SUCCESSFUL | HECHO (`evidencia/dirigidos-1.txt`, 11 tests, 0 fallos) |

### H1.S4 — Regresión y gates
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Regresión `aportes` | 0 fallos | `./gradlew --continue --rerun-tasks :servicios:aportes:{test,integrationTest,webTest,testBarrido,check}` → BUILD SUCCESSFUL | HECHO (95+240+121+4, 0 fallos; `evidencia/regresion-aportes.txt`) |
| H1.S4.M2 | Esquema ×2 | `sql/aplicar.sql` exit 0 dos veces sobre la misma base | `psql -f sql/aplicar.sql` ×2 (`evidencia/esquema-x2.txt`) | HECHO (exit=0 ×2) |
| H1.S4.M3 | `ci_pasos.sh` | 15/15 `FALLOS: ninguno` | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | HECHO (15 `exit=0`, `FALLOS: ninguno`; `evidencia/ci-pasos.txt`) |
| H1.S4.M4 | Merge limpio | sin conflictos contra nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` → exit 0 | HECHO (`evidencia/merge-tree.txt`) |
| H1.S4.M5 | README de aportes + REPORTE | evento documentado | `grep -n cuota_en_mora servicios/aportes/README.md` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Consumidor en `garantia` inexistente (A1) | El expediente no se abre solo | Evento publicado y documentado; DECISION_REQUIRED a Pablo |
| Cuotas que vencen después de abrir N quedan `PENDIENTE` (A3) | Mora no visible hasta otro evento | Registrado como deuda |
| Docker Hub 429 | Testcontainers no arranca | `mirror.gcr.io` |
