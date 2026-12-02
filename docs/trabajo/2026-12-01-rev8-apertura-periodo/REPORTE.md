> **AVANCE: 30 / 30 — 100 %.** Cuarta pasada (EJEC8 @56e5b870): PASS con observaciones — R8-18 y R8-19 cerrados; nuevos R8-21 Media, R8-20 y R8-22 Baja. Tercera: PASS con observaciones; segunda: FAIL (R8-13, ya cerrado); primera: PASS con observaciones.

# Reporte — REV8 · revisión estricta de EJEC8 (apertura de periodos, B-15)

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev8-apertura-periodo` (solo docs)
- Revisado: `claude/mvp-ejec8-apertura-periodo` @ `54cfb980` vs `origin/dev` @ `da44e755`
- Peldaño de esta revisión: los veredictos PASS están en `VERIFIED` (reproducidos en runtime: Postgres real con `svc_grupos`,
  stack real 16/16, recorrido real); sin cambios de producto propios.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | V1 causa raíz vs síntomas | `grep -rn "grupos.periodo" servicios/*/src/main` | PASS, INFORME §V1 |
| H1.S1.M2 | V2 rojo→verde con rol real | `./gradlew :servicios:grupos:integrationTest --tests '*CU21AperturaDePeriodosTest*'` (con y sin la línea) | 8/0 verde · 8/5 rojo · mutación 8/1; `evidencia/v2-*.txt`, `mutacion-orden-raw.txt` |
| H1.S1.M3 | V3 concurrencia | dos sesiones psql reales + prueba extra | PASS, `evidencia/v3-concurrencia-sql-real.txt`, `v3-v4-bordes-raw.txt` (3/0) |
| H1.S1.M4 | V4 zona y bordes | prueba extra con `Reloj.fijo` | PASS, INFORME §V4 |
| H1.S1.M5 | V5 regla N-1 | `grep` en docs + consulta | BLOCKED (DECISION_REQUIRED), `evidencia/v5-n-1-impago.txt` |
| H1.S1.M6 | V6 visibilidad | `docker logs` + `grupos.shedlock` | FAIL, `evidencia/v6-v8-trabajo-real.txt` |
| H1.S1.M7 | V7 cuota 1 / eventos | lectura + recorrido P5 | PASS, INFORME §V7 |
| H1.S1.M8 | V8 recorrido real | `python3 scripts/ciclo_central_recorrido.py` | P5·apertura, P5, P7, Cuadre PASS; `evidencia/v8-recorrido.txt` |
| H1.S1.M9 | V9 palabras | tabla | FAIL (Baja), INFORME §V9 |
| H1.S1.M10 | Informe + publicación | `git ls-remote origin claude/mvp-rev8-apertura-periodo` | ver commit |

Regresión de `grupos` reproducida: `BUILD SUCCESSFUL in 2m 39s` · test 125/0 · integrationTest 345/0 · webTest 184/0 · testBarrido 2/0.

## Completado — segunda vuelta

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S1.M1 | Diff H5 revisado | `git diff --stat 54cfb980..33949ce5` | 33 archivos; INFORME §Segunda vuelta |
| H2.S1.M2 | Gates de CI | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | PASS `FALLOS: ninguno`, `evidencia/v2/v2-ci-pasos.txt` |
| H2.S1.M3 | Regresión | `./gradlew --rerun-tasks -p servicios/{grupos,aportes} integrationTest check` | PASS grupos 128/349/184/2 y aportes 81/181/106/4, 0 fallidos |
| H2.S1.M4 | Recorrido real | `python3 scripts/ciclo_central_recorrido.py` | P7 PASS sin endpoint manual; `evidencia/v2/v2-recorrido.txt` |
| H2.S1.M5 | Carrera | `CU21Rev8CarreraTest` (temporal) | 15/15 rondas: cuotas=3, generaciones=1 |
| H2.S1.M6 | Kafka real: rechazo y fallo transitorio | `kafka-console-producer` + REVOKE/GRANT en el stack descartable | FAIL del producto (R8-13 Alta): lag 0, cuotas 0 |
| H2.S1.M7 | 3 decimales y gherkin | mutación del `catch`; `verificar_criterios.py` con el CU-21 anterior | rojo 2/1 → verde; 5 FALLAS sin los escenarios |
| H2.S1.M8 | Informe publicado | `git ls-remote` | ver commit |

## Completado — tercera pasada

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H3.S1.M1 | Diff H6 revisado | `git diff --stat 33949ce5..f9ac75db` | INFORME §Tercera pasada |
| H3.S1.M2 | Escenario R8-13 | REVOKE→apertura→GRANT en el stack real | PASS: 3 cuotas, 1 generación, 1 marca; la vuelta siguiente no crea nada |
| H3.S1.M3 | Hueco de retención | `kafka-delete-records` (doble de la expiración) | Hueco confirmado → R8-18 Media |
| H3.S1.M4 | R8-16 | `CU21Rev8CarreraTest` (temporal) | 30/30 rondas, 0 excepciones con orden invertido |
| H3.S1.M5 | Gates | `ci_pasos.sh`; `--rerun-tasks` grupos y aportes | FALLOS: ninguno; 128/349/184/2 y 85/186/106/4, 0 fallidos |
| H3.S1.M6 | Publicación | `git ls-remote` | ver commit |

## Completado — cuarta pasada

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H4.S1.M1 | Diff H7 revisado | `git log f9ac75db..56e5b870` | INFORME §Cuarta pasada |
| H4.S1.M2 | Hueco de retención | REVOKE → apertura → `kafka-delete-records` → GRANT | PASS: 6 cuotas para 6 cupos, 1 generación, sin repetir |
| H4.S1.M3 | Autorización `GET /aportes/periodos/{id}/cuotas` | `sondear_cuotas.py` | PASS: solo `grupos` 200; las otras 9 identidades 401/403; directo sin gateway 401 |
| H4.S1.M4 | Reversa en el mayor | SQL propio | PASS: espejo exacto, neto 0.00 |
| H4.S1.M5 | Gates | `ci_pasos.sh`; `--rerun-tasks`; recorrido | FALLOS: ninguno; grupos 132/361/184/2 y aportes 90/195/120/4, 0 fallidos; RESULTADO coincide |
| H4.S1.M6 | Publicación | `git ls-remote` | ver commit |

## A medias

ninguna

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| Correcciones R8-01..R8-12 | TODO (no es de esta sesión: revisión sin cambios de producto) | dueño de `grupos` (R8-01,02,03,05,06,07,08), `aportes` (R8-10), plataforma (R8-09), guion (R8-11), EJEC8 (R8-12) |
| R8-13 (Alta, segunda vuelta) | CERRADO en la tercera pasada; queda R8-18 | dueño de `comun-mensajeria` (reintento/DLT) y EJEC8 (reconciliación «periodo ABIERTO sin obligaciones») |
| R8-14 (Media) | TODO — DECISION_REQUIRED | Pablo valida los 5 criterios de CU-21 |
| R8-18 (Media) · R8-19 (Baja) | CERRADOS en la cuarta pasada | EJEC8: tópico compactado o reconciliación contra la fuente de verdad; separar fallidos de rechazados |
| R8-20 (Baja) · R8-21 (Media) · R8-22 (Baja) | TODO | EJEC8: cobertura parcial, consulta por lotes o marca de confirmado, chequeo de espejo en el guion |
| R8-04 / V5 | BLOQUEADO — DECISION_REQUIRED | Pablo: regla de apertura con N-1 impago y grupos sin sorteo |

## Evidencia

Índice en `evidencia/`: `v8-stack-arranque.txt`, `v2-verde-raw.txt` (primer intento: `generateJooq` sin base en 5433, ENVIRONMENT, resuelto
levantando el stack), `v2-v3-v4-raw.txt`, `v2-rojo-raw.txt`, `mutacion-orden-raw.txt`, `mutacion-mal-armada-bucle-raw.txt`,
`v3-v4-bordes-raw.txt`, `v3-concurrencia-sql-real.txt`, `v5-n-1-impago.txt`, `v6-v8-trabajo-real.txt`, `v8-recorrido.txt`,
`v8-recorrido-archivo-del-guion.txt`, `regresion-grupos-raw.txt`, `CU21Rev8AperturaBordesTest.java.txt` (prueba extra, no commiteada como test).
Barrido de datos personales: las únicas coincidencias de 8 dígitos son fragmentos de UUID (`X-Request-Id`, `Idempotency-Key`); datos sintéticos.

## No cubierto

Ver INFORME §No cubierto (ShedLock con dos contenedores, carrera endpoint/consumidor de la cuota 1, cron por omisión, R8-06 en runtime, otros 14 servicios).

## Desvíos del plan

- Segunda vuelta: se probó el código de EJEC8 en un checkout desacoplado de `33949ce5`; un `git merge` accidental de esa rama sobre esta se deshizo con `git reset --hard origin/claude/mvp-rev8-apertura-periodo` antes de cualquier commit (esta rama sigue siendo solo docs). Inyección de fallos en el stack descartable: `REVOKE`/`GRANT INSERT ON aportes.evento_consumido`.

- Se levantó `dockerd` y el stack completo (el plan contemplaba BLOCKED si no había daemon).
- La prueba extra se renombró a `CU21Rev8…` porque el corredor `integrationTest` solo toma `CU*Test`.
- Primera mutación mal armada (precedencia `AND … OR`) colgó la suite hasta `timeout 590` (rc=124); se rehízo bien y se dejó
  como evidencia de R8-03. Quedó un contenedor de Testcontainers huérfano; se borró (`docker rm -f`).
- El guion del recorrido escribe en `docs/trabajo/2026-12-01-ejec5-punta-a-punta/evidencia/`; ese archivo se movió a esta carpeta.

## Riesgos residuales

Los de los hallazgos Media del INFORME (sin rastro de la transición, sin visibilidad, bucle sin timeout, regla N-1 sin decidir).

## Decisiones y ambigüedades

- A Pablo: las tres preguntas de INFORME §Ambigüedades.
- Decisión de esta revisión: un ítem con regla de negocio no escrita se califica BLOCKED, no PASS.
