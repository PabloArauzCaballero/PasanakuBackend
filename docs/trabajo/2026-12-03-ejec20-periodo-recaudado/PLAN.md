# Plan — EJEC-20 · aportes publica `aportes.periodo_recaudado`

- Fecha: 2026-12-03 · Repos: PasanakuBackend (monorepo) · Rama: `claude/mvp-ejec20-periodo-recaudado` (desde `origin/claude/nice-mayer-29szbv` @ 85c3d8e1f)
- Predecesor: F3.L2.M01 (consumidor en `entregas`), EJEC-8 (riesgo de la reversa, REPORTE ~l.330)
- Resultado observable: cuando el último aporte periódico de un periodo se acredita (CU-21, webhook firmado o pago con saldo),
  `aportes.evento_dominio` recibe, en la MISMA transacción, UN evento `aportes.periodo_recaudado` con el payload exacto del
  pacto; el relevo lo publica en `aportaya.aportes.periodo_recaudado` y `entregas` lo puede leer.
- Kill-test: acreditar todas las cuotas de un periodo y contar `SELECT count(*) FROM aportes.evento_dominio WHERE tipo='aportes.periodo_recaudado'` → si es 0 (hoy) o >1, no está hecho.

## Hallazgos (fase 1)
- H-1 Pacto: `contratos/pactos/aportes-entregas-periodo-recaudado.json` — campos `periodoId, grupoId, motivo(COMPLETO|GRACIA_VENCIDA), ocurridoEn`; agregado `periodo`; cabeceras `event_id, correlation_id`; sin importes.
- H-2 Consumidor: `servicios/entregas/.../consumo/ConsumidorDePeriodoRecaudadoKafka.java` (lee con `LecturaDelSobre`); su prueba de pacto `PactosDeLaEntregaAutomaticaTest`.
- H-3 Outbox: `plataforma/comun-mensajeria/.../Outbox.java` escribe `<esquema>.evento_dominio` con la misma `DSLContext` (misma transacción); `EventoDominio.tema()` = `aportaya.` + tipo; `EnvelopeDeEvento` pone `event_id`=id de la fila y `correlation_id`.
- H-4 Punto de completitud: toda acreditación pasa por `CU21CobrarAporte.acreditar` (webhook vía rutas → cu21; `CU21PagarConSaldo` → `cobro.acreditar`). Bloquea la obligación `FOR UPDATE`, no el periodo.
- H-5 "Recaudado" lo calcula `RecaudoDelPeriodo.calcular` sobre `RecaudoRepositorio.obligacionesDelPeriodo` (APORTE_PERIODICO no ANULADO); es la misma cifra que `entregas` pregunta en `GET /aportes/periodos/{id}/recaudo`.
- H-6 Reversa: `CU14RevertirAporte` devuelve la cuota a PENDIENTE; `entregas` (`CU22EntregarPozoCompleto.fondear`) vuelve a preguntar el recaudo al dueño ANTES de fondear y `FondeoDelPozo` deja el faltante como pendiente (regla 98.4.2).
- H-7 `evento_dominio` es plantilla generada (`scripts/generar_ddl.py::_ddl_infra`); sin unicidad por agregado.

## Alcance
- IN: emisión COMPLETO desde CU-21 (outbox), candado por periodo, prueba de contrato productor, tests dirigidos, análisis de la reversa.
- OUT: motivo `GRACIA_VENCIDA` (lo dispara el vencimiento de gracia/mora → EJEC-19); pasarela/infra (EJEC-18b); apertura de periodos; esquema (no se agrega tabla ni índice: ver decisión D-1).
- Ambigüedades:
  - A-1 "exactamente una vez por periodo" vs. reversa+re-pago: se toma **una vez por transición incompleto→completo**. Reintentos, webhook doble y concurrencia NO duplican; si una reversa lo deja incompleto y otro pago lo completa de nuevo, sale un segundo COMPLETO (el pacto declara "puede llegar más de una vez" y `entregas` reactiva su saga `EN_CURSO` con un aviso nuevo). Confirmar con Pablo.
  - A-2 Cobertura del fondo (`monto_cubierto_garantia`) que complete el periodo sin pago: no emite COMPLETO (el pacto ata COMPLETO al último aporte confirmado); queda para GRACIA_VENCIDA/EJEC-19.
- D-1 Unicidad: candado transaccional `pg_advisory_xact_lock` por periodo + detección de transición dentro de la transacción del pago (sin SELECT-luego-INSERT fuera de candado). No se agrega índice UNIQUE porque A-1 admite más de un COMPLETO legítimo por periodo y el payload exacto no admite una "generación".

## H1 — aportes publica periodo_recaudado
**CA:** Dado un periodo con N cuotas periódicas, cuando se acredita la última, entonces hay exactamente 1 evento `aportes.periodo_recaudado` (motivo COMPLETO) con el payload del pacto, en la misma transacción; con cuotas faltantes, 0; ante webhook duplicado o acreditaciones concurrentes, 1.
**DoD:** dirigidos PASS · contractTest aportes y pacto consumidor entregas PASS · regresión aportes/entregas (test, webTest, integrationTest, contractTest, sagaTest) · testBarrido · esquema ×2 · `ci_pasos.sh` 15/15 · `git merge-tree` limpio.
**Estado:** A MEDIAS — microtareas 12/12 HECHO; peldaño TESTED: falta la evidencia cruzada de la regla 98.8 (relevo→Kafka→entregas vivo, caída del dependido, traza) para VERIFIED

### H1.S1 — Emisión por outbox
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `AvisoDePeriodoRecaudado` (aplicación): candado por periodo + faltante antes/después + `outbox.emitir` con payload del pacto | compila | `./gradlew :servicios:aportes:compileJava` exit 0 | HECHO (evidencia/h1s1-compila.txt) |
| H1.S1.M2 | Enganche en `CU21CobrarAporte.acreditar` (solo APORTE_PERIODICO) | compila y CU21Test sigue verde | `:servicios:aportes:integrationTest --tests '*CU21Test*'` PASS | HECHO (h1s2m1-dirigidos.txt: CU-21 ejercitado en los 6 casos) |

### H1.S2 — Pruebas dirigidas
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `CU21PeriodoRecaudadoTest`: completo→1, incompleto→0, último pago duplicado→1, dos últimas concurrentes→1, reversa→ no retracta y re-pago→2º aviso, recargo no emite | 6 casos PASS | `integrationTest --tests '*CU21PeriodoRecaudadoTest*'` | HECHO (h1s2m1-dirigidos.txt 6/6; h1s2m1-mutacion-sin-candado.txt) |
| H1.S2.M2 | `PeriodoRecaudadoContratoTest` (productor): payload exacto = campos del pacto, sin importes, tipo/tema/agregado/cabeceras | PASS | `:servicios:aportes:contractTest` | HECHO (h1s2m2-contrato-productor.txt 3/3) |
| H1.S2.M3 | Consumidor: `PactosDeLaEntregaAutomaticaTest` lee el payload real del productor | PASS | `:servicios:entregas:test --tests '*PactosDeLaEntregaAutomatica*'` | HECHO (h1s2m3-h1s3-entregas.txt 5/5) |

### H1.S3 — Reversa
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Decisión con evidencia: re-verificación contra el dueño (98.4.2) vs evento compensatorio | test de entregas que muestra fondeo con faltante = CON_PENDIENTE citado y corrido | `:servicios:entregas:test --tests '*EntregaAutomaticaTest*'` PASS + nota en REPORTE | HECHO (h1s2m3-h1s3-entregas.txt 12/12 + decision en REPORTE) |

### H1.S4 — Regresión y gates
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S4.M1 | Regresión aportes | verde | `:servicios:aportes:test webTest integrationTest contractTest sagaTest testBarrido` | HECHO (h1s4m1-regresion-aportes.log) |
| H1.S4.M2 | Regresión entregas | verde | `:servicios:entregas:test webTest integrationTest contractTest sagaTest testBarrido` | HECHO (h1s4m2-regresion-entregas.log) |
| H1.S4.M3 | Esquema ×2 (sin cambio de esquema: confirma que no hay deriva) | exit 0 ×2 | `aplicar.sql` dos veces sobre postgres limpio | HECHO (h1s4m3-esquema-x2.txt) |
| H1.S4.M6 | (agregada en ejecución) Gates 6b/6d en rojo por los tests nuevos: SQL con `+` → text blocks; criterios gherkin de CU-21 en la bóveda con el nombre exacto de cada prueba | 6b y 6d exit 0; dirigidos re-verdes | `verificar_seguridad.py`, `verificar_criterios.py`, rerun dirigidos+contrato+barrido | HECHO (h1s4m6-rerun-tras-gates.txt) |
| H1.S4.M4 | `ci_pasos.sh` 15/15 | 15/15 | `scripts/ci_pasos.sh` (o equivalente) | HECHO (h1s4m4-ci-pasos.txt 15/15) |
| H1.S4.M5 | `git merge-tree` limpio contra nice-mayer | sin conflictos | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | HECHO (h1s4m5-merge-tree.txt) |

## H2 — EJEC-20b · corrección del FAIL de REV-20 (R20-01 Alta, R20-06, R20-03, R20-04, R20-05)
- Fuente: `origin/claude/mvp-rev20-periodo-recaudado:docs/trabajo/2026-12-03-rev20-periodo-recaudado/INFORME.md` (FAIL: 1 Alta, 5 Baja).
- Resultado observable: un periodo que dejó de estar recaudado (reversa CU-14, reembolso CU-19 o compensación de núcleo en CU-21) **no se desembolsa**: CU-28 relee `GET /aportes/periodos/{id}/recaudo` (dueño, regla 98.4.2) FUERA de la transacción de escritura, justo antes de emitir, y responde 422 AP-CU28-23 con el faltante; con `aportes` caído, 422 AP-CU28-24 (denegar por omisión). Ninguna orden nace.
- Kill-test: `CU28Rev20ReversaTrasFondeoTest` invertido — con el doble de aportes informando faltante 500 tras la autorización, si nace una orden o el contador de consultas a aportes no sube, NO está hecho.
- Alcance IN: CU-28 (`CU28EmitirDesembolso`, `CondicionesDeEmision`), contrato entregas (códigos aditivos 2.12.0), tests dirigidos de entregas (3 niveles, regla 65), tests de aportes que muestran que CU-19 y la compensación de núcleo bajan el recaudo que lee el dueño, pacto (R20-03), decisiones R20-04/R20-05, REPORTE.
- Alcance OUT: evento compensatorio `periodo_no_recaudado` (no hace falta: la barrera está donde sale la plata); qué hacer si la reversa llega DESPUÉS del desembolso (DECISION_REQUIRED, Tesorería/Pablo); R20-02 (sin camino vivo, queda como riesgo).
- Decisión D-2 (patrón existente, regla 00.1.4): misma forma que la medida de CU-134 (`titularDeLaCuenta` readOnly → consulta remota → `emitir`), pero DENTRO de `CU28EmitirDesembolso.emitir` para que no haya camino que la saltee: `emitir` deja de ser `@Transactional`; lee el periodo en una transacción de solo lectura, pregunta a `aportes` sin transacción (invariante 6) y escribe en otra (`TransactionTemplate`). Llamado dentro de una transacción ajena (pruebas), se une a ella.
- Desvío D-3: EJEC-10 todavía NO está en nice-mayer (`git log origin/claude/nice-mayer-29szbv | grep -i ejec10` vacío) y reescribió CU-28 por completo (`CondicionesDeEmision`, `EntradaOrden` nueva): el conflicto era seguro, así que se fusionó `origin/claude/mvp-ejec10-entregas-stepup` @087dc9588 (REV-10 10.ª pasada PASS) ANTES de tocar CU-28, como manda la tarea en caso de conflicto. Fusión sin conflictos.

**CA:** Dado un turno fondeado y autorizado, cuando `aportes` informa un faltante (por reversa, reembolso o compensación) o no responde, entonces CU-28 no emite la orden (422 AP-CU28-23 / AP-CU28-24) y la consulta al dueño ocurrió; con el recaudo completo, emite como antes.
**DoD:** dirigidos rojo→verde · regresión aportes, entregas y núcleo (test, webTest, integrationTest, contractTest, sagaTest) `--rerun-tasks` 0 fallos · testBarrido · esquema ×2 · `ci_pasos.sh` 15/15 · merge-tree limpio contra EJEC-10 y nice-mayer.
**Estado:** HECHO a nivel microtareas (15/15); peldaño TESTED — VERIFIED pendiente de la evidencia cruzada 98.8 (dos servicios vivos)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S0.M1 | Fusionar EJEC-10 (087dc9588) antes de tocar CU-28 | merge sin conflicto | `git merge --no-ff origin/claude/mvp-ejec10-entregas-stepup` exit 0 + compila entregas | HECHO (evidencia/h2s0m1-merge-ejec10.txt) |
| H2.S1.M1 | Invertir `CU28Rev20ReversaTrasFondeoTest` (traído de la rama de la revisora) y verlo ROJO | rojo con la causa esperada (nace la orden) | `:servicios:entregas:integrationTest --tests '*CU28Rev20*'` FAIL | HECHO (evidencia/h2s1m1-rojo.txt) |
| H2.S1.M2 | Barrera en CU-28: relectura del recaudo fuera de la tx + AP-CU28-23/24 en `CondicionesDeEmision` | test invertido VERDE | mismo comando PASS | HECHO (evidencia/h2s1m2-verde.txt; CU28Test 10/10 sigue verde) |
| H2.S1.M3 | Tres niveles del contrato (regla 65): correcto (recaudo completo emite), límite (faltante 0.01; periodo ajeno; recaudo con sobrante), inválido (aportes caído) | 7 casos PASS | `--tests '*CU28RecaudoVigenteTest*'` | HECHO (evidencia/h2s1m3-tres-niveles.txt, 7/7) |
| H2.S1.M4 | Contrato entregas 2.12.0 (códigos aditivos) + CU-28 en la bóveda con criterios | gates 6b/6d exit 0 | `verificar_criterios.py`, contractTest entregas | HECHO (evidencia/h2s1m4-contrato-y-gates.txt) |
| H2.S2.M1 | aportes: CU-19 (reembolso) y compensación de núcleo bajan el recaudo que lee el dueño (lo que entregas consulta) | 2 casos PASS | `:servicios:aportes:integrationTest --tests '*CU19RecaudoTrasReembolso*' --tests '*CU21RecaudoTrasCompensacion*'` (nombre corregido al ejecutar) | HECHO (evidencia/h2s2m1-recaudo-cu19-compensacion.txt) |
| H2.S3.M1 | R20-03: pacto y consumidor dicen que el productor existe | pacto válido, pruebas de pacto verdes | `contractTest` aportes + `PactosDeLaEntregaAutomaticaTest` | HECHO (evidencia/h2s3m1-pacto.txt: 3/3 y 6/6) |
| H2.S3.M2 | R20-04 / R20-05 documentados como DECISION_REQUIRED con supuesto y dueño; decisión del REPORTE corregida | texto en REPORTE | revisión del diff del REPORTE | HECHO (REPORTE «Decisiones y ambigüedades») |
| H2.S4.M1 | Regresión aportes `--rerun-tasks` | 0 fallos | `:servicios:aportes:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido}` | HECHO (evidencia/h2s4m1-regresion-aportes.txt: 95/121/237/3/0/4, 0 fallos) |
| H2.S4.M2 | Regresión entregas `--rerun-tasks` | 0 fallos | ídem entregas + spotlessCheck | HECHO (evidencia/h2s4m2-regresion-entregas.txt: 62/102/220/4/0/2, 0 fallos; 1.ª corrida rojo por tamaño de CU-28, corregido) |
| H2.S4.M3 | Regresión núcleo `--rerun-tasks` | 0 fallos | ídem nucleo-financiero | HECHO (evidencia/h2s4m3-regresion-nucleo.txt: 112/120/544/12/0/4, 0 fallos) |
| H2.S4.M4 | Esquema ×2 | exit 0 ×2 | `aplicar.sql` dos veces | HECHO (evidencia/h2s4m4-esquema-x2.txt: exit 0 ×2, humo 165 OK / 0 FALLA, 62 selladas) |
| H2.S4.M5 | `ci_pasos.sh` 15/15 | 15/15 | `evidencia/ci_pasos.sh` | HECHO (evidencia/h2s4m5-ci-pasos.txt: 15× exit=0, FALLOS: ninguno) |
| H2.S4.M6 | merge-tree contra EJEC-10 y nice-mayer | sin conflictos | `git merge-tree --write-tree` ×2 | HECHO (evidencia/h2s4m6-merge-tree.txt: exit 0 ×2; EJEC-10 avanzó a b19d7d8d0 y chocó en el comentario de prueba_humo.sql: fusionado tomando su resolución, ambos son ancestros de HEAD) |
| H2.S4.M7 | (agregada en ejecución) Fusionar nice-mayer 53d7c5f6b: 6 conflictos heredados de EJEC-10 (los mismos que registró la integración 25) + bóveda CU-28 correlativa 01–24 (el gate de la bóveda exige códigos correlativos y EJEC-10 no había anotado 09–22) | `verificar_boveda.py` y `verificar_criterios.py` exit 0 | `git merge --no-ff origin/claude/nice-mayer-29szbv` + gates | HECHO (commit 3c5a3389f; boveda sin FALLA, criterios «Sin divergencias») |

## H3 — EJEC-20c · relevo de la integración 31 (ROJA, no integrada)
**Origen:** `origin/claude/nice-mayer-29szbv:docs/trabajo/2026-12-01-mvp-ciclo-central/evidencia/integracion-31-NO-integrada.txt` — rojo 1 spotlessCheck (2 tests nuevos de EJEC-20); rojo 2 testBarrido: `CU21CobrarAporte.java` 302 líneas (> 300) al combinar EJEC-19 + EJEC-20.
**CA:** Dado el árbol de EJEC-20 fusionado con nice-mayer (integraciones 28–30), cuando corren spotlessCheck, check estático, testBarrido y la regresión de aportes/entregas, entonces todo sale verde sin tocar tests, sin subir límites y sin cambiar comportamiento.
**DoD:** gates de abajo con salida literal en `evidencia/h3-*.txt`; `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` limpio.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Fusionar `origin/claude/nice-mayer-29szbv` (int. 28 EJEC-18, 29 EJEC-19, 30 EJEC-10); conflicto de `CU-21 Cobrar el aporte del período.md` resuelto conservando ambos escenarios | sin marcadores de conflicto | `grep -c '<<<<<<<'` = 0 + commit de merge | HECHO (commit 1048f955a; 0 marcadores) |
| H3.S1.M2 | `spotlessApply` en aportes (solo formato de CU19RecaudoTrasReembolsoTest y CU21RecaudoTrasCompensacionTest) | spotlessCheck exit 0 | `./gradlew :servicios:aportes:spotlessCheck` | HECHO (commit fbdd2ff3a; spotlessCheck aportes exit 0 en h3-s2m1-barrido.txt) |
| H3.S2.M1 | Partir `CU21CobrarAporte`: el cálculo del recargo diario de las vencidas pasa a la colaboradora `RecargoDeLasVencidas` (mismo paquete); `generarRecargos` delega; API pública igual | < 300 líneas y testBarrido verde | `wc -l` + `./gradlew :servicios:aportes:testBarrido` | HECHO (evidencia/h3-s2m1-barrido.txt: 258 líneas, testBarrido exit 0) |
| H3.S3.M1 | spotlessCheck + `check -x test -x jacocoTestCoverageVerification -x jacocoTestReport` | exit 0 | `./gradlew spotlessCheck` + `./gradlew check -x …` | HECHO (evidencia/h3-s3m1-estatico.txt: spotlessCheck exit=0, check exit=0) |
| H3.S3.M2 | Regresión `--rerun-tasks` aportes (test webTest integrationTest contractTest sagaTest) | 0 fallos | `./gradlew :servicios:aportes:{…} --rerun-tasks` | HECHO (evidencia/h3-s3m2-regresion-aportes.txt: 97/130/271/3, 0 fallos) |
| H3.S3.M3 | Regresión `--rerun-tasks` entregas (ídem) | 0 fallos | `./gradlew :servicios:entregas:{…} --rerun-tasks` | HECHO (evidencia/h3-s3m3-regresion-entregas.txt: 62/102/220/4, 0 fallos) |
| H3.S3.M4 | Esquema ×2 + semillas ×2 (0 inserts la 2.ª) + prueba_humo 0 FALLA | exit 0, 0 ERROR | `psql -f sql/aplicar.sql` ×2 | HECHO (evidencia/h3-s3m4-esquema-x2.txt: exit 0 ×2, semillas 126→0, humo 0 FALLA) |
| H3.S3.M5 | `ci_pasos.sh` 15/15 | 15/15 | `bash docs/trabajo/2026-12-02-pre-pr/evidencia/ci_pasos.sh` | HECHO (evidencia/h3-s3m5-ci-pasos.txt: 15× exit=0) |
| H3.S3.M6 | merge-tree contra nice-mayer | sin conflictos | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | HECHO (evidencia/h3-s3m6-merge-tree.txt: exit 0) |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Deadlock fila-obligación ↔ candado de periodo | pago abortado | orden fijo: fila primero, periodo después; nadie toma fila tras el candado |
| Sin candado, dos últimos pagos concurrentes ven al otro pendiente → 0 eventos | entrega nunca sale | test de concurrencia real |
| Reversa después del fondeo | ~~plata ya entregada~~ | H2: CU-28 relee al dueño antes de emitir; queda solo la reversa DESPUÉS del desembolso: DECISION_REQUIRED (Pablo/Tesorería) |
| Ventana entre la relectura y la escritura (ms) | una reversa en ese instante pasa | riesgo residual declarado; la ventana bajó de días a milisegundos |
