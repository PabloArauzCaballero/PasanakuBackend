# Reporte — EJEC-20 · aportes publica `aportes.periodo_recaudado`

> **AVANCE: 12 / 12 — 100 %.** Microtareas todas HECHO; el hito queda en peldaño `TESTED`+regresión, NO `VERIFIED` (falta E2E cruzado, regla 98.8).

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec20-periodo-recaudado` (desde `origin/claude/nice-mayer-29szbv` @ 85c3d8e1f)
- Peldaño: emisión `TESTED` (dirigidos + contrato productor/consumidor contra PostgreSQL real); `VERIFIED` no: el relevo a Kafka y `entregas` vivo no se ejercitaron juntos.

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

## A medias
### H1 (hito) — peldaño, no microtarea
- Qué anda: emisión por outbox en la transacción del pago, una vez por transición, probada contra PostgreSQL real (dirigidos, concurrencia, reversa, contrato productor/consumidor) y regresión verde.
- Qué no anda / no se probó: el camino vivo relevo→Kafka→`ConsumidorDePeriodoRecaudadoKafka`→saga con los dos servicios levantados; caída de `entregas` con el evento en el tópico; traza con `correlationId` cruzando servicios (regla 98.8, puntos 3–5).
- Qué falta exactamente: levantar compose con Kafka, `aportes` y `entregas` con `aportaya.entrega-automatica.habilitada=true` y un `MetodoDeDesembolso` (hoy DECISION_REQUIRED), pagar un periodo completo y observar `entregas.estado_saga`; apagar `entregas`, pagar, volver a prender.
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
- Relevo outbox→Kafka→`ConsumidorDePeriodoRecaudadoKafka` de punta a punta con los dos servicios vivos (el relevo es el genérico de `comun-mensajeria`, cubierto por su `OutboxE2ETest`; la entrega automática está apagada por omisión: `aportaya.entrega-automatica.habilitada`).
- Motivo `GRACIA_VENCIDA`: no se emite (OUT: lo dispara el vencimiento de gracia → lote EJEC-19).
- Cobertura del fondo de garantía que complete el periodo sin pago: no emite (A-2).
- Las suites corren con el usuario dueño del contenedor, no con `svc_aportes` (`pg_advisory_xact_lock` no exige privilegio).

## Desvíos del plan
- H1.S1.M2 se verificó con los dirigidos (que ejercitan CU-21 entero) en vez de `*CU21Test*`; `CU21Test` corre en la regresión H1.S4.M1.
- Sin cambio de esquema (D-1): no se tocó `generar_ddl.py` ni `sql/`.
- Se agregó H1.S4.M6: la 1ª corrida de `ci_pasos.sh` dio 13/15 (6b: SQL concatenado con `+` en dos tests nuevos; 6d: pruebas `CU21*` sin criterio en la bóveda). Clase `TEST_BUG`. Se pasaron a text blocks y se agregaron 5 escenarios gherkin a `docs/CasosDeUso/CU-21 Cobrar el aporte del período.md` con el nombre exacto de cada prueba (el de concurrencia usa el prefijo admitido `concurrencia:`). El escenario de la reversa codifica la ambigüedad A-1: si Pablo decide otra cosa, cambia ese criterio y su prueba.
- Fuera del alcance de código pero tocado: la bóveda de CU-21 (solo criterios nuevos, nada existente cambió).

## Riesgos residuales
- Reversa DESPUÉS del fondeo/desembolso: el aviso no la cubre ni un evento compensatorio la cubriría (la plata ya salió). Qué hacer con un aporte revertido de un turno ya entregado es **DECISION_REQUIRED (Pablo)** — el riesgo que dejó EJEC-8 queda acotado a ese caso.
- La unicidad descansa en el candado transaccional y la transición medida dentro de la transacción, no en un índice UNIQUE (D-1). Toda escritura que mueva `monto_pagado` de cuotas periódicas fuera de CU-21 (hoy solo CU-14 lo baja) debería pasar por el mismo candado si algún día pudiera completar un periodo.

## Decisiones y ambigüedades
- **Reversa (pedido de la tarea):** basta la verificación contra el dueño (regla 98.4.2); NO hace falta evento compensatorio ni contrato nuevo. Evidencia: (1) `CU22EntregarPozoCompleto.fondear` vuelve a preguntar `GET /aportes/periodos/{id}/recaudo` antes de fondear y `FondeoDelPozo` deja el faltante como pendiente; (2) `EntregaAutomaticaTest` «con faltante la saga queda EN_CURSO, esperando otro aviso del mismo periodo» PASS; (3) `CU21PeriodoRecaudadoTest.reversa…` muestra que tras la reversa el dueño ya informa faltante 500 y que el re-pago emite un aviso nuevo que reactiva esa saga (`SagaDeEntregaAutomaticaRepositorio.avisar` pasa `EN_CURSO`→`INICIADA`). Un evento «retractación» no cambiaría nada: entregas nunca confía en la cifra del evento. El caso no cubierto (reversa después del desembolso) es DECISION_REQUIRED de negocio, no de contrato.
- **A-1 (confirmar con Pablo):** «exactamente una vez por periodo» se implementó como una vez por transición incompleto→completo. Reintentos, webhook doble y concurrencia no duplican (tests); reversa + re-pago sí emite un segundo COMPLETO, que el pacto admite («puede llegar más de una vez») y que la saga de entregas necesita para no quedar EN_CURSO para siempre.
- **A-2 (confirmar con Pablo):** cobertura de garantía no dispara COMPLETO (el pacto lo ata al último aporte confirmado).
- **D-1:** sin índice UNIQUE sobre el outbox: chocaría con A-1 y el payload exacto del pacto no admite un campo de generación.
