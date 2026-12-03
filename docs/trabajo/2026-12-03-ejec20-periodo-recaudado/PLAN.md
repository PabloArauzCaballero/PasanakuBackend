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

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Deadlock fila-obligación ↔ candado de periodo | pago abortado | orden fijo: fila primero, periodo después; nadie toma fila tras el candado |
| Sin candado, dos últimos pagos concurrentes ven al otro pendiente → 0 eventos | entrega nunca sale | test de concurrencia real |
| Reversa después del fondeo | plata ya entregada | fuera del evento: DECISION_REQUIRED (Pablo) |
