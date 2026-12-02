# Plan — REV-7 · Revisión ultra estricta de EJEC-7 (importe con moneda, nucleo-financiero)

- Fecha: 2026-12-02 · Repo: PasanakuBackend · Rama revisada: `claude/mvp-ejec7-importe-con-moneda` @ `2119b2aa` vs `origin/dev` @ `da44e755`
- Rama de este informe: `claude/mvp-rev7-moneda` (solo docs) · Orquestadora: session_01979NUjuGtxGjtpR6w8PLXu
- Resultado observable: la orquestadora recibe `INFORME.md` con veredicto PASS/FAIL/BLOCKED por ítem (1–10), salida literal reproducida y hallazgos R7-NN con severidad.
- Kill-test: un veredicto PASS sin salida reproducida en esta sesión.

## Alcance
- IN: `docs/trabajo/2026-12-01-rev7-moneda/**` (PLAN, REPORTE, INFORME, evidencia).
- OUT: cualquier código de producto (no se corrige nada; mutantes se aplican y revierten en el árbol, sin commit).

## H1 — Informe de revisión
**CA:** Dado el diff EJEC-7, cuando la orquestadora lee el INFORME, entonces cada ítem 1–10 tiene veredicto y salida literal.
**DoD:** `test -s INFORME.md` + `git status` limpio fuera de docs/trabajo/2026-12-01-rev7-moneda + push.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | (1) diff vs alcance y desvíos | lista de archivos clasificada | `git diff --stat origin/dev...2119b2aa` | HECHO |
| H1.M2 | (2) regresión + dirigidos | salida reproducida | `./gradlew :servicios:nucleo-financiero:test webTest integrationTest` | HECHO |
| H1.M3 | (3) compatibilidad contrato/generadores | análisis con modelos generados | grep modelos Dart/Angular + compilación Dart si posible | HECHO (Dart sin compilar: sin SDK, declarado) |
| H1.M4 | (4) moneda del cierre con 2 monedas | camino de código + test | test AP-CU51-07 | HECHO |
| H1.M5 | (5) JOIN reversos | DDL FK/PK revisado | grep DDL | HECHO |
| H1.M6 | (6) mutante BOB | mutante reproducido | gradle dirigido con mutante | HECHO |
| H1.M7 | (7) esquema: deriva, reversibilidad, nombres | aplicación real ×2 sobre base dev | psql + verificador deriva | HECHO |
| H1.M8 | (8) catálogo de operaciones CI | paso reproducido | `python3 scripts/generar_catalogo_operaciones.py && git diff --stat` | HECHO |
| H1.M9 | (9) barrido ≥5 de 15 | archivo:línea verificado | grep | HECHO |
| H1.M10 | (10) palabras vs evidencia | tabla | lectura cruzada | HECHO |
| H1.M11 | INFORME + REPORTE + push + mensaje | archivos y push | `git push` exit 0 | HECHO |

## H2 — Segunda vuelta sobre `845f4682` (pedido de la orquestadora, 2026-12-02)
**CA:** Dada la corrección de EJEC-7, cuando la orquestadora lee el INFORME, entonces cada hallazgo R7-01..11 tiene estado re-verificado con salida literal.
**DoD:** pasos de CI reproducidos + regresión + vitest real; `evidencia/segunda-vuelta/`; push.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.M1 | Diff 2119b2aa..845f4682 | archivos clasificados | `git diff --stat` | HECHO |
| H2.M2 | Pasos de CI python que fallaban + resto | exit 0 cada uno | `S2-ci-python.txt` | HECHO |
| H2.M3 | Esquema dev→rama ×2 + CHECK + inválidos | rechaza XYZ/bob/EUR | `S2-esquema.txt` | HECHO |
| H2.M4 | Regresión del servicio | 739/739 | `S2-regresion.txt` | HECHO |
| H2.M5 | Simulado vitest real + backoffice | 427/427 · 1434/1434 | `S2-simulado-vitest.txt`, `S2-backoffice.txt` | HECHO |
| H2.M6 | Mutante sin CHECK | test en rojo | `S2-mutante-check.txt` | HECHO |
| H2.M7 | Procedencia BOB/USD (97.4) | fuente citada | INFORME §Segunda vuelta | HECHO |
| H2.M8 | INFORME/REPORTE + push + aviso | push exit 0 | `git push` | HECHO |

## H3 — Tercera vuelta sobre `8f48d8ce` (B-47, pedido de la orquestadora, 2026-12-02)
**CA:** Dado el fix B-47, cuando la orquestadora lee el INFORME, entonces cada pregunta (rojo→verde, concurrencia, cuadre, falla a mitad, evento, R-AUD-15 sobre datos, 91.6, TEST_BUG, 98.4) tiene veredicto con salida.
**DoD:** `evidencia/tercera-vuelta/` + push. **Estado:** HECHO

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H3.M1 | Rojo→verde con mutante | `S3-rojo-verde.txt` | HECHO |
| H3.M2 | Concurrencia ×5 | `S3-concurrencia-x5.txt` | HECHO |
| H3.M3 | Falla a mitad + contra-asiento previo (prueba temporal) | `S3-prueba-temporal.txt` | HECHO |
| H3.M4 | R-AUD-15 sobre duplicados | `S3-raud15-datos-existentes.txt` | HECHO |
| H3.M5 | Evento vs consumidor garantia | `S3-regresion.txt` | HECHO |
| H3.M6 | Regresión 745 | `S3-regresion.txt` | HECHO |
| H3.M7 | CI python | `S3-ci-python.txt` | HECHO |
| H3.M8 | INFORME/REPORTE + push + aviso | `git push` | HECHO |

## H4 — Cuarta pasada sobre `6e035c79` (R7-14..17) · **Estado:** HECHO
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H4.M1 | Adopción adversarial (A/B/C) | `S4-adopcion.txt` | HECHO |
| H4.M2 | DO con duplicados reales (R-AUD-15 y R-BIL-33) | `S4-do-duplicados.txt` | HECHO |
| H4.M3 | CU14ContraAsientoTest 11/11 | `S4-adopcion.txt` | HECHO |
| H4.M4 | Regresión --rerun-tasks | `S4-regresion.txt` | HECHO |
| H4.M5 | ci_pasos.sh | `S4-ci-pasos.txt` | HECHO |
| H4.M6 | INFORME + push + aviso | `git push` | HECHO |

## H5 — Quinta pasada EJEC-7b (`e950b783..16450ae1`) · **Estado:** HECHO
| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H5.M1 | Revisión estática con 2 subagentes de solo lectura (lotes disjuntos) | informes recibidos; Altas re-verificadas | HECHO |
| H5.M2 | Esquema ×2 + deriva | `S5-esquema.txt` | HECHO |
| H5.M3 | Rojo→verde de las 2 sumas | `S5-rojo-verde-sumas.txt` | HECHO |
| H5.M4 | Regresión de 6 servicios --rerun-tasks | `S5-regresion.txt` | HECHO |
| H5.M5 | ci_pasos | `S5-ci-pasos.txt` | HECHO |
| H5.M6 | INFORME + push + aviso | `git push` | HECHO |
