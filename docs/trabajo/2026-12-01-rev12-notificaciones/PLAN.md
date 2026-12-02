# Plan — REV-12 · revisión ultra estricta de EJEC-12 (notificaciones, traza Kafka, DLT, patrón de log)

- Fecha: 2026-12-02 · Repo: PasanakuBackend · Rama revisada: `claude/mvp-ejec12-notificaciones` @ `250eada37` contra `origin/dev`
- Rama de este trabajo: `claude/mvp-rev12-notificaciones` (solo docs; las pruebas de reproducción viven en el scratchpad o se borran)
- Resultado observable: `INFORME.md` con veredicto PASS/FAIL/BLOCKED por ítem (1–9) con salida literal y hallazgos R12-NN.
- Kill-test: un ítem con veredicto sin comando + salida pegada.

## Alcance
- IN: reproducir y juzgar los 9 ítems del encargo; escribir INFORME/PLAN/REPORTE; push; aviso a la orquestadora.
- OUT: corregir código de producto (prohibido por el encargo). Las pruebas de reproducción temporales NO se commitean.

## H1 — Informe de revisión
**CA:** Dado el encargo, cuando se lee el INFORME, entonces cada ítem 1–9 tiene veredicto con evidencia literal.
**DoD:** `grep -c "Veredicto" INFORME.md` ≥ 9; evidencia en `evidencia/`.
**Estado:** HECHO

### H1.S1 — Reproducciones
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | (1) %maskPii con dato sintético en ambos patrones y con excepción | salida literal | prueba temporal → `evidencia/r1-maskpii.txt` | HECHO (`evidencia/r1-maskpii.txt`) |
| H1.S1.M2 | (2) DLT con broker `auto.create=false` (como TEST/CI) | se observa bloqueo o no | prueba temporal → `evidencia/r2-dlt.txt` | HECHO (`evidencia/r2-dlt-sin-autocreate.txt`) |
| H1.S1.M3 | (3)(4)(5)(6) lectura + pruebas de CU-80/avisos | tests en verde/rojo | `gradlew ... integrationTest` → `evidencia/r3-cu80.txt` | HECHO (`evidencia/r3-cu80-aislamiento-y-sin-aviso.txt`) |
| H1.S1.M4 | (7) traza inválida en el interceptor Kafka | MDC con valor crudo o validado | prueba temporal → `evidencia/r7-traza.txt` | HECHO (`evidencia/r7-traza-invalida.txt`) |
| H1.S1.M5 | (8) regresión --rerun-tasks y ci_pasos.sh | salida literal | → `evidencia/r8-*.txt` | HECHO |
| H1.S1.M6 | (9) palabras del REPORTE vs evidencia | tabla | INFORME §9 | HECHO (INFORME §9) |
| H1.S1.M7 | Ampliación pedida por la orquestadora: revisar `6b9ab449b` (reproceso DLT, métrica, WARN, R5-12) | veredicto con salida | `Rev12ReprocesoTest` → `evidencia/r9-reproceso-6b9ab449b.txt` | HECHO |
| H1.S1.M8 | 2.ª pasada sobre `f5a42e159` (pedido de la orquestadora) | veredicto por cierre con salida | `evidencia/s2…s6-*-f5a42e159.txt` | HECHO |

### H1.S2 — Entrega
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | INFORME + REPORTE escritos | archivos existen | `ls` | HECHO |
| H1.S2.M2 | Push solo docs | rama remota | `git log origin/claude/mvp-rev12-notificaciones -1` | HECHO |
| H1.S2.M3 | Aviso ≤15 líneas a la orquestadora | send_message ok | resultado de la herramienta | HECHO |
