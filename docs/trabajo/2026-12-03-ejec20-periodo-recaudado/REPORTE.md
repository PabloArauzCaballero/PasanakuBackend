# Reporte — EJEC-20 · aportes publica `aportes.periodo_recaudado`

> **AVANCE: 6 / 11 — 54,5 %.** Regresión y gates (H1.S4) en curso.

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

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S4.M1–M5 | TODO | regresión aportes/entregas, esquema ×2, ci_pasos 15/15, merge-tree (en curso) |

## Evidencia
```text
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

## Riesgos residuales
- Reversa DESPUÉS del fondeo/desembolso: el aviso no la cubre ni un evento compensatorio la cubriría (la plata ya salió). Qué hacer con un aporte revertido de un turno ya entregado es **DECISION_REQUIRED (Pablo)** — el riesgo que dejó EJEC-8 queda acotado a ese caso.
- La unicidad descansa en el candado transaccional y la transición medida dentro de la transacción, no en un índice UNIQUE (D-1). Toda escritura que mueva `monto_pagado` de cuotas periódicas fuera de CU-21 (hoy solo CU-14 lo baja) debería pasar por el mismo candado si algún día pudiera completar un periodo.

## Decisiones y ambigüedades
- **Reversa (pedido de la tarea):** basta la verificación contra el dueño (regla 98.4.2); NO hace falta evento compensatorio ni contrato nuevo. Evidencia: (1) `CU22EntregarPozoCompleto.fondear` vuelve a preguntar `GET /aportes/periodos/{id}/recaudo` antes de fondear y `FondeoDelPozo` deja el faltante como pendiente; (2) `EntregaAutomaticaTest` «con faltante la saga queda EN_CURSO, esperando otro aviso del mismo periodo» PASS; (3) `CU21PeriodoRecaudadoTest.reversa…` muestra que tras la reversa el dueño ya informa faltante 500 y que el re-pago emite un aviso nuevo que reactiva esa saga (`SagaDeEntregaAutomaticaRepositorio.avisar` pasa `EN_CURSO`→`INICIADA`). Un evento «retractación» no cambiaría nada: entregas nunca confía en la cifra del evento. El caso no cubierto (reversa después del desembolso) es DECISION_REQUIRED de negocio, no de contrato.
- **A-1 (confirmar con Pablo):** «exactamente una vez por periodo» se implementó como una vez por transición incompleto→completo. Reintentos, webhook doble y concurrencia no duplican (tests); reversa + re-pago sí emite un segundo COMPLETO, que el pacto admite («puede llegar más de una vez») y que la saga de entregas necesita para no quedar EN_CURSO para siempre.
- **A-2 (confirmar con Pablo):** cobertura de garantía no dispara COMPLETO (el pacto lo ata al último aporte confirmado).
- **D-1:** sin índice UNIQUE sobre el outbox: chocaría con A-1 y el payload exacto del pacto no admite un campo de generación.
