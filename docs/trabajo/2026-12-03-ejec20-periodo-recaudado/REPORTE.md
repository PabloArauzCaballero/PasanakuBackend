# Reporte — EJEC-20 · aportes publica `aportes.periodo_recaudado` (+ EJEC-20b: corrección del FAIL de REV-20; + EJEC-20c: relevo de la integración 31)

> **AVANCE: 36 / 36 — 100 %.** H1 12/12 · H2 (EJEC-20b) 15/15 · H3 (EJEC-20c) 9/9 HECHO. Integración 31 (ROJA) corregida: spotlessCheck y testBarrido verdes; `CU21CobrarAporte` 302→258 líneas (recargo diario a `RecargoDeLasVencidas`); regresión aportes/entregas `--rerun-tasks` 0 fallos; esquema ×2, semillas ×2, humo 0 FALLA, `ci_pasos.sh` 15/15, merge-tree limpio. Hito en peldaño `TESTED`, NO `VERIFIED` (falta la evidencia cruzada de la regla 98.8 con los servicios vivos).

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec20-periodo-recaudado` (desde `origin/claude/nice-mayer-29szbv` @ 85c3d8e1f; + merge de `origin/claude/mvp-ejec10-entregas-stepup` @087dc9588)
- Revisión que dio FAIL: `origin/claude/mvp-rev20-periodo-recaudado:docs/trabajo/2026-12-03-rev20-periodo-recaudado/INFORME.md` (1 Alta · 5 Baja).
- Peldaño: H1 emisión `TESTED`; H2 barrera de CU-28 `TESTED` contra el DOBLE de `aportes` (regla 65) + recaudo real de `aportes` tras CU-19 y compensación contra PostgreSQL real. `VERIFIED` no: los dos servicios vivos juntos no se ejercitaron (regla 98.8).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `AvisoDePeriodoRecaudado`: candado `pg_advisory_xact_lock` por periodo + faltante antes/después + `outbox.emitir` con el payload del pacto | `./gradlew :servicios:aportes:compileJava` | exit 0 — `evidencia/h1s1-compila.txt` |
| H1.S1.M2 | Enganche en `CU21CobrarAporte.acreditar` (única puerta de acreditación: webhook, cobro y pago con saldo) en la MISMA transacción | `integrationTest --tests '*CU21PeriodoRecaudadoTest*'` | 6/6 PASS — `evidencia/h1s2m1-dirigidos.txt` |
| H1.S2.M1 | Dirigidos: completo→1 · incompleto (y pago a medias)→0 · último pago duplicado→1 · 2 últimas concurrentes ×10 periodos→1 c/u · reversa no retracta y re-pago→2º aviso · recargo→sin aviso | idem | 6/6 PASS; kill-test sin candado → `ronda 1 expected 1 but was 0` (`evidencia/h1s2m1-mutacion-sin-candado.txt`) |
| H1.S2.M2 | Prueba de contrato PRODUCTOR contra el mismo JSON del pacto: claves exactas = `campos` = `ejemplo`, tipo, tópico, agregado, clave = periodo, motivo en el enumerado, `ocurridoEn` UTC, sin importes | `./gradlew :servicios:aportes:contractTest` | 3/3 PASS — `evidencia/h1s2m2-contrato-productor.txt` |
| H1.S2.M3 | Mitad consumidora del pacto sigue verde | `:servicios:entregas:test --tests '*PactosDeLaEntregaAutomaticaTest*'` | 5/5 PASS — `evidencia/h1s2m3-h1s3-entregas.txt` |
| H1.S3.M1 | Decisión sobre la reversa, con evidencia (ver «Decisiones») | `:servicios:entregas:test --tests '*EntregaAutomaticaTest*'` | 12/12 PASS |
| H1.S4.M1 | Regresión aportes | `:servicios:aportes:test webTest integrationTest contractTest sagaTest testBarrido` | BUILD SUCCESSFUL — test 95 · webTest 121 · integrationTest 235 · contractTest 3 · testBarrido 4 · sagaTest sin clases; 0 fallas — `evidencia/h1s4m1-regresion-aportes.log` |
| H1.S4.M2 | Regresión entregas | `:servicios:entregas:test webTest integrationTest contractTest sagaTest testBarrido` | BUILD SUCCESSFUL — test 49 · webTest 65 · integrationTest 77 · testBarrido 2 · contractTest/sagaTest sin clases; 0 fallas — `evidencia/h1s4m2-regresion-entregas.log` |
| H1.S4.M3 | Esquema ×2 (sin cambio de esquema) | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 sobre base vacía | exit 0 ×2, 0 ERROR; diff de `sql/ docs/entidades/ generar_ddl.py` vacío — `evidencia/h1s4m3-esquema-x2.txt` |
| H1.S4.M6 | Gates 6b/6d (rojos en la 1ª corrida por mis tests) corregidos | `verificar_seguridad.py`, `verificar_criterios.py` + rerun | exit 0; dirigidos 6/6, contrato 3/3, barrido 4/4 — `evidencia/h1s4m6-rerun-tras-gates.txt` |
| H1.S4.M4 | `ci_pasos.sh` (jobs boveda+contratos) | `bash evidencia/ci_pasos.sh` | 15× exit=0, `FALLOS: ninguno` — `evidencia/h1s4m4-ci-pasos.txt` |
| H1.S4.M5 | Sin conflictos con nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | árbol `40662bc6…`, exit 0; nice-mayer es ancestro — `evidencia/h1s4m5-merge-tree.txt` |
| H2.S0.M1 | EJEC-10 (REV-10 PASS) fusionado ANTES de tocar CU-28 (aún no está en nice-mayer y reescribió CU-28) | `git merge --no-ff origin/claude/mvp-ejec10-entregas-stepup` + `compileTestJava` entregas/aportes | sin conflictos, exit 0 — `evidencia/h2s0m1-merge-ejec10.txt` |
| H2.S1.M1 | Test de la revisora `CU28Rev20ReversaTrasFondeoTest` INVERTIDO y visto en ROJO | `:servicios:entregas:integrationTest --tests '*CU28Rev20*'` | 1 failed: «Expecting code to raise a throwable» (la orden nacía) — `evidencia/h2s1m1-rojo.txt` |
| H2.S1.M2 | CU-28 relee el recaudo del DUEÑO fuera de la transacción justo antes de emitir y bloquea con faltante (AP-CU28-23) o sin respuesta (AP-CU28-24) | mismo + `*CU28Test*` | Rev20 1/1 PASS, CU28Test 10/10 — `evidencia/h2s1m2-verde.txt` |
| H2.S1.M3 | Tres niveles del contrato (regla 65): correcto (emite y consulta 1 vez), límite (1 centavo de faltante, sobrante, reintento idempotente tras reversa = misma orden), inválido (aportes caído, otro periodo, otra moneda) | `--tests '*CU28RecaudoVigente*'` | 7/7 PASS — `evidencia/h2s1m3-tres-niveles.txt` |
| H2.S1.M4 | Contrato entregas 2.12.0 (AP-CU28-23/24 aditivos, nota de versión 16) + precondición 5 y criterios en la bóveda de CU-28 | `verificar_criterios.py`, `verificar_seguridad.py`, contractTest+webTest entregas | 6d «Sin divergencias», 6b OK; contractTest 4/4, webTest 102/102 — `evidencia/h2s1m4-contrato-y-gates.txt` |
| H2.S2.M1 | R20-06: CU-19 (reembolso aprobado) y la compensación de núcleo (CU-21) bajan el recaudo que informa `aportes` → CU-28 los frena igual que a CU-14 | `:servicios:aportes:integrationTest --tests '*CU19RecaudoTrasReembolso*' --tests '*CU21RecaudoTrasCompensacion*'` | 1/1 + 1/1 PASS (faltante 0 → 500) — `evidencia/h2s2m1-recaudo-cu19-compensacion.txt` |
| H2.S3.M1 | R20-03: pacto `VIGENTE` (productor existe, sin retractación: CU-28 relee) y javadoc del consumidor al día | `:servicios:aportes:contractTest` + `PactosDeLaEntregaAutomaticaTest` | 3/3 y 6/6 PASS — `evidencia/h2s3m1-pacto.txt` |
| H2.S3.M2 | R20-04 y R20-05 documentados (decisión / DECISION_REQUIRED) y decisión de la reversa CORREGIDA en este reporte | revisión del diff de `REPORTE.md` | ver «Decisiones y ambigüedades» |
| H2.S4.M1 | Regresión aportes | `./gradlew :servicios:aportes:{test,webTest,integrationTest,contractTest,sagaTest,testBarrido} --rerun-tasks` | BUILD SUCCESSFUL: 95 · 121 · 237 · 3 · 0 · 4, 0 fallos — `evidencia/h2s4m1-regresion-aportes.txt` |
| H2.S4.M2 | Regresión entregas (+ spotlessCheck) | ídem entregas | BUILD SUCCESSFUL: 62 · 102 · 220 · 4 · 0 · 2, 0 fallos (1.ª corrida: testBarrido rojo, CU-28 en 325 líneas → extraídas `RecaudoAntesDeEmitir` y `EscrituraDeLaOrden` sin cambio de comportamiento) — `evidencia/h2s4m2-regresion-entregas.txt` |
| H2.S4.M3 | Regresión núcleo | ídem nucleo-financiero | BUILD SUCCESSFUL: 112 · 120 · 544 · 12 · 0 · 4, 0 fallos — `evidencia/h2s4m3-regresion-nucleo.txt` |
| H2.S4.M4 | Esquema ×2 | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 sobre base vacía + humo | exit 0 ×2, 0 ERROR; humo 165 OK / 0 FALLA, 62 selladas; `generar_ddl.py` sin diff — `evidencia/h2s4m4-esquema-x2.txt` |
| H2.S4.M5 | `ci_pasos.sh` | `bash evidencia/ci_pasos.sh` (árbol commiteado, tras el último merge) | 15× exit=0, `FALLOS: ninguno` — `evidencia/h2s4m5-ci-pasos.txt` |
| H2.S4.M6 | Sin conflictos con EJEC-10 (b19d7d8d0) ni nice-mayer (53d7c5f6b) | `git merge-tree --write-tree HEAD <rama>` ×2 | exit 0 ×2; ambas son ancestros de HEAD — `evidencia/h2s4m6-merge-tree.txt` |
| H2.S4.M7 | nice-mayer 53d7c5f6b fusionado (6 conflictos heredados de EJEC-10, resueltos como la integración 25) + bóveda CU-28 correlativa 01–24 | `verificar_boveda.py`, `verificar_criterios.py` | sin FALLA, «Sin divergencias» (commit 3c5a3389f) |
| H3.S1.M1 | Merge de `origin/claude/nice-mayer-29szbv` @4ffb760c4 (int. 28 EJEC-18, 29 EJEC-19, 30 EJEC-10); conflicto de `CU-21 Cobrar el aporte del período.md` con ambos escenarios | `grep -c '<<<<<<<'` | 0 — commit 1048f955a |
| H3.S1.M2 | `spotlessApply` aportes: solo formato de `CU19RecaudoTrasReembolsoTest` y `CU21RecaudoTrasCompensacionTest` (7+/4−, sin cambio de aserciones) | `:servicios:aportes:spotlessCheck` | exit 0 — commit fbdd2ff3a |
| H3.S2.M1 | `CU21CobrarAporte` 302→258 líneas: el bucle del recargo diario pasa a `RecargoDeLasVencidas` (mismo paquete, package-private); `generarRecargos` delega; API pública y records sin cambio | `:servicios:aportes:testBarrido` | exit 0, BarridoTest 2/2 — `evidencia/h3-s2m1-barrido.txt` |
| H3.S3.M1 | Estático global | `./gradlew spotlessCheck` + `check -x test -x jacocoTestCoverageVerification -x jacocoTestReport` | exit 0 ×2 — `evidencia/h3-s3m1-estatico.txt` |
| H3.S3.M2 | Regresión aportes `--rerun-tasks` | `:servicios:aportes:{test,webTest,integrationTest,contractTest,sagaTest}` | 97/130/271/3/sin clases, 0 fallos — `evidencia/h3-s3m2-regresion-aportes.txt` |
| H3.S3.M3 | Regresión entregas `--rerun-tasks` | ídem entregas | 62/102/220/4/sin clases, 0 fallos — `evidencia/h3-s3m3-regresion-entregas.txt` |
| H3.S3.M4 | Esquema ×2 + semillas ×2 + humo (base nueva) | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2, `sembrar.sql` ×2, `prueba_humo.sql` | exit 0 ×2, 0 ERROR; INSERT n>0: 126 → 0; humo 165 OK / 0 FALLA — `evidencia/h3-s3m4-esquema-x2.txt` |
| H3.S3.M5 | `ci_pasos.sh` | `bash docs/trabajo/2026-12-02-pre-pr/evidencia/ci_pasos.sh` | 15× exit=0, FALLOS: ninguno — `evidencia/h3-s3m5-ci-pasos.txt` |
| H3.S3.M6 | merge-tree contra nice-mayer | `git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD` | exit 0, sin conflictos — `evidencia/h3-s3m6-merge-tree.txt` |

## A medias
### H1 (hito) — peldaño, no microtarea
- Qué anda: emisión por outbox en la transacción del pago, una vez por transición, probada contra PostgreSQL real (dirigidos, concurrencia, reversa, contrato productor/consumidor) y regresión verde.
- Qué no anda / no se probó: el camino vivo relevo→Kafka→`ConsumidorDePeriodoRecaudadoKafka`→saga con los dos servicios levantados; caída de `entregas` con el evento en el tópico; traza con `correlationId` cruzando servicios (regla 98.8, puntos 3–5).
- Qué falta exactamente: levantar compose con Kafka, `aportes` y `entregas` con `aportaya.entrega-automatica.habilitada=true` y un `MetodoDeDesembolso` (hoy DECISION_REQUIRED), pagar un periodo completo y observar `entregas.estado_saga`; apagar `entregas`, pagar, volver a prender.
- Dónde quedó: rama `claude/mvp-ejec20-periodo-recaudado`, compila, todo verde.

### H2 (hito EJEC-20b) — peldaño, no microtarea
- Qué anda: CU-28 relee el recaudo del dueño fuera de la transacción y no emite con faltante (AP-CU28-23) ni sin respuesta (AP-CU28-24); probado rojo→verde y en tres niveles contra el doble de `aportes`; del lado de `aportes`, CU-19 y la compensación de núcleo bajan el recaudo que se relee (PostgreSQL real). Regresión de los tres servicios, esquema, `ci_pasos` y merge-tree en verde.
- Qué no anda / no se probó: CU-28 contra `aportes` REAL levantado; caída real del contenedor de `aportes` (regla 98.8.4); traza con `correlationId` cruzando servicios.
- Qué falta exactamente: levantar `aportes` + `entregas`, fondear y autorizar un turno, revertir una cuota en `aportes` (CU-14/CU-19) y pedir la orden por HTTP → esperar 422 AP-CU28-23; apagar `aportes` y repetir → 422 AP-CU28-24.
- Dónde quedó: rama `claude/mvp-ejec20-periodo-recaudado`, compila, todo verde.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Motivo `GRACIA_VENCIDA` | TODO (fuera de lote) | lote de vencimiento de gracia/mora (EJEC-19) |
| E2E cruzado 98.8 | TODO | decisión del método de desembolso (Pablo) para habilitar la entrega automática |

## Evidencia
```text
$ bash evidencia/ci_pasos.sh   (árbol commiteado @18322e491)
15 × exit=0 · FALLOS: ninguno
$ git merge-tree --write-tree origin/claude/nice-mayer-29szbv HEAD
40662bc60a6efb929863ef1e8cee51f3ab6f9604  exit=0
$ ./gradlew :servicios:aportes:integrationTest --tests '*CU21PeriodoRecaudadoTest*'
BUILD SUCCESSFUL in 31s   → TEST-...CU21PeriodoRecaudadoTest.xml tests="6" skipped="0" failures="0" errors="0"
$ (mutación: sin pg_advisory_xact_lock) mismo comando
CU21PeriodoRecaudadoTest > concurrencia ... FAILED  [ronda 1] expected: 1 but was: 0
$ ./gradlew :servicios:aportes:contractTest
BUILD SUCCESSFUL in 12s   → PeriodoRecaudadoPactoContratoTest tests="3" failures="0" errors="0"
$ ./gradlew :servicios:entregas:test --tests '*PactosDeLaEntregaAutomaticaTest*' --tests '*EntregaAutomaticaTest*'
BUILD SUCCESSFUL in 12s   → EntregaAutomaticaTest 12/12 · PactosDeLaEntregaAutomaticaTest 5/5
```

## No cubierto
- EJEC-20c: no se corrió la regresión de otros servicios ni el front (el cambio es solo de `servicios/aportes`; el merge trae lo ya integrado en nice-mayer, verificado por su integración 30). El partido de `CU21CobrarAporte` no tiene test nuevo propio: lo cubren los existentes de recargo (`CU21Test`, `CU21ZonaHorariaTest`, `CU21EventoDeAporteTest`) dentro de la regresión de aportes.
- Relevo outbox→Kafka→`ConsumidorDePeriodoRecaudadoKafka` de punta a punta con los dos servicios vivos (el relevo es el genérico de `comun-mensajeria`, cubierto por su `OutboxE2ETest`; la entrega automática está apagada por omisión: `aportaya.entrega-automatica.habilitada`).
- Motivo `GRACIA_VENCIDA`: no se emite (OUT: lo dispara el vencimiento de gracia → lote EJEC-19).
- Cobertura del fondo de garantía que complete el periodo sin pago: no emite (A-2).
- Las suites corren con el usuario dueño del contenedor, no con `svc_aportes` (`pg_advisory_xact_lock` no exige privilegio).

- EJEC-20b: CU-28 con `aportes` REAL levantado (se ejercitó contra el doble declarado; la cifra real tras CU-19/compensación se probó del lado de aportes, por separado). Caída real del contenedor de aportes (98.8.4) no ejercitada: se simuló con `seCae()`.

## Desvíos del plan
- EJEC-20c: el contenedor no traía Postgres en 5433 ni Docker en marcha (jOOQ y Testcontainers los necesitan): se levantó el cluster 16 local en 5433 con rol/base `pasanaku` + `sql/aplicar.sql`, y `dockerd` con `postgres:16` desde `mirror.gcr.io` (Docker Hub 429). No cambia código.
- EJEC-20b: el hook de cierre marcó `buildSrc/.kotlin/` (caché local del compilador Kotlin de Gradle) como no versionado; se agregó a `.gitignore` (1 línea) en vez de commitear un artefacto.
- EJEC-20b: H2.S4.M7 agregada en ejecución (merge de nice-mayer con sus conflictos y la bóveda de CU-28 correlativa: el gate exige códigos 01..N seguidos y EJEC-10 había agregado 09–22 solo al OpenAPI; los nombres de 15–21 en la bóveda los derivé de los mensajes del código, porque el OpenAPI no los nombra).
- EJEC-20b: EJEC-10 avanzó durante el turno (b19d7d8d0, su propio merge de nice-mayer); se fusionó otra vez tomando su versión del comentario de `prueba_humo.sql`.
- H1.S1.M2 se verificó con los dirigidos (que ejercitan CU-21 entero) en vez de `*CU21Test*`; `CU21Test` corre en la regresión H1.S4.M1.
- Sin cambio de esquema (D-1): no se tocó `generar_ddl.py` ni `sql/`.
- Se agregó H1.S4.M6: la 1ª corrida de `ci_pasos.sh` dio 13/15 (6b: SQL concatenado con `+` en dos tests nuevos; 6d: pruebas `CU21*` sin criterio en la bóveda). Clase `TEST_BUG`. Se pasaron a text blocks y se agregaron 5 escenarios gherkin a `docs/CasosDeUso/CU-21 Cobrar el aporte del período.md` con el nombre exacto de cada prueba (el de concurrencia usa el prefijo admitido `concurrencia:`). El escenario de la reversa codifica la ambigüedad A-1: si Pablo decide otra cosa, cambia ese criterio y su prueba.
- Fuera del alcance de código pero tocado: la bóveda de CU-21 (solo criterios nuevos, nada existente cambió).

- EJEC-20b D-3: se fusionó EJEC-10 en la rama ANTES de tocar CU-28 (la tarea lo pedía vía nice-mayer cuando lo incluyera, o al final si había conflicto). EJEC-10 todavía no estaba en nice-mayer y reescribió CU-28 entero, así que el conflicto era seguro; fusionarlo primero evitó corregir dos veces. Fusión sin conflictos.
- EJEC-20b: el DoD de H2.S2.M1 nombraba `*RecaudoTrasReversa*`; las pruebas quedaron como `CU19RecaudoTrasReembolsoTest` y `CU21RecaudoTrasCompensacionTest` (el gate 6d asocia la prueba al CU por el nombre del archivo).
- EJEC-20b: los nombres de las pruebas de la revisora y de los rechazos se ajustaron al formato del gate 6d (prefijo «Rechaza»/«Reintento», o criterio gherkin en la bóveda), sin cambiar ninguna aserción.

## Riesgos residuales
- Reversa DESPUÉS del fondeo y ANTES del desembolso: cerrada por EJEC-20b (CU-28 relee). Queda una ventana de milisegundos entre la relectura y la escritura de la orden (la pregunta va fuera de la transacción a propósito): una reversa justo en ese instante pasa. Antes la ventana era de días.
- Reversa DESPUÉS del desembolso: DECISION_REQUIRED (Pablo) — ver Decisiones.
- R20-02 (Baja): la completitud solo se detecta en CU-21; hoy ningún otro código escribe `monto_cubierto_garantia` ni pasa obligaciones a `ANULADO`, pero no hay guarda que lo impida. Queda como riesgo, sin test centinela en este turno.
- El doble de `aportes` (`DoblesDelPozo.Aportes`) ignora el periodo que se le pregunta; el adaptador real (`RecaudoPorHttp`) se cubre en `AdaptadoresDelPozoTest`, no con `aportes` vivo.
- La unicidad descansa en el candado transaccional y la transición medida dentro de la transacción, no en un índice UNIQUE (D-1). Toda escritura que mueva `monto_pagado` de cuotas periódicas fuera de CU-21 (hoy solo CU-14 lo baja) debería pasar por el mismo candado si algún día pudiera completar un periodo.

- **Heredado de EJEC-10, fuera de alcance:** la integración 25 (nice-mayer 53d7c5f6b) dejó a EJEC-10 en ROJO por `yarn test:front` (`@aportaya/simulado`, ejemplo `entregas/consultarEntrega` con `fondeadaPor` no-uuid por un bug de `uuidDe()` en `packages/simulado/src/muestra.ts`). Como esta rama contiene EJEC-10, ese gate de front también estaría en rojo acá: no se corrió ni se tocó (otro paquete; lo destraba el relevo de EJEC-10). Integrar EJEC-20b depende de que EJEC-10 se integre antes o junto.
- Ventana de milisegundos entre la relectura del recaudo y la escritura de la orden (ver arriba).

## Decisiones y ambigüedades
- **Reversa — decisión CORREGIDA en EJEC-20b (REV-20 R20-01).** La decisión original de EJEC-20 («basta la verificación contra el dueño al fondear; un evento retractación no cambiaría nada: entregas nunca confía en la cifra del evento») era **falsa para el tramo fondeo → autorización → desembolso**: la relectura ocurría solo al fondear y CU-28 emitía por el pozo de la foto vieja (REV-20 lo ejecutó: orden por 6000.00 con faltante 500, 0 consultas a aportes). Decisión vigente: sigue sin evento compensatorio, pero la verificación contra el dueño (regla 98.4.2) se hace **también donde sale la plata**: `CU28EmitirDesembolso.emitir` deja de ser `@Transactional`, lee el periodo de la entrega, pregunta `GET /aportes/periodos/{id}/recaudo` FUERA de toda transacción (invariante 6, mismo patrón que `CU28AnularOrden`) y escribe en otra transacción con el recaudo como precondición (`CondicionesDeEmision.exigirRecaudoVigente`): faltante de hoy > pendiente del fondeo → 422 AP-CU28-23; sin respuesta o periodo ajeno → 422 AP-CU28-24 (denegar por omisión). Cubre las tres vías que devuelven cuotas a pendiente: CU-14, CU-19 y la compensación de núcleo (R20-06). El reintento con la misma clave devuelve la orden existente sin volver a preguntar (idempotencia, regla 91.1.4). No se agregó la barrera a la autorización: la plata sale en CU-28, y la autorización puede ocurrir días antes.
- **Reversa DESPUÉS del desembolso:** DECISION_REQUIRED (Pablo / Tesorería): qué pasa con un aporte revertido de un turno ya pagado (recupero al beneficiario, cobertura del fondo del grupo o deuda del aportante). No es de contrato.
- **R20-04 (Baja, preexistente en entregas, la activa EJEC-20) — decisión técnica, diferida y registrada:** `RegistroDelFondeo` usa el mismo código 22-09 para «turno liquidado por el camino anterior» (permanente) y para «la entrega ya no estaba bloqueada» (carrera, transitorio), y `EntregaAutomatica` trata 22-09 como reintentable: la saga de un turno del camino viejo se posterga en cada barrido sin pasar a FALLIDA. No se corrige en EJEC-20b porque (a) no mueve plata ni duplica (el fondeo no ocurre), (b) la entrega automática está apagada por omisión, y (c) separar el código es un cambio de contrato de entregas que pertenece a su dueño. Propuesta para el dueño de entregas: código nuevo no reintentable para «camino anterior» (o tope de intentos → FALLIDA con alerta). Confirmar con: dueño de entregas (EJEC-10 / F3.L2.M01).
- **R20-05 (Baja) — DECISION_REQUIRED (dueño de ADR-055 / Pablo):** la entrega automática fondea apenas se completa el periodo con `fechaProgramada = reloj.hoy()` y el método del puerto; la mesa que llega después recibe el fondeo existente (no hay duplicado: candado por turno + fondeo único). Pregunta: ¿la fecha programada es la del turno o la de completitud? Supuesto vigente (sin cambio): la de completitud; el desembolso igual exige autorización humana y ahora la relectura del recaudo en CU-28.
- **A-1 (confirmar con Pablo):** «exactamente una vez por periodo» se implementó como una vez por transición incompleto→completo. Reintentos, webhook doble y concurrencia no duplican (tests); reversa + re-pago sí emite un segundo COMPLETO, que el pacto admite («puede llegar más de una vez») y que la saga de entregas necesita para no quedar EN_CURSO para siempre.
- **A-2 (confirmar con Pablo):** cobertura de garantía no dispara COMPLETO (el pacto lo ata al último aporte confirmado).
- **D-1:** sin índice UNIQUE sobre el outbox: chocaría con A-1 y el payload exacto del pacto no admite un campo de generación.
