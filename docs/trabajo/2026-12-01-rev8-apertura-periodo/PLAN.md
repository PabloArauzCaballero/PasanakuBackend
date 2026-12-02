# Plan — REV8 · revisión estricta de EJEC8 (apertura de periodos, B-15)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo docs) · Predecesor: EJEC8 `claude/mvp-ejec8-apertura-periodo` @ `54cfb980`
- Resultado observable: Pablo y la orquestadora leen en `INFORME.md` un veredicto PASS/FAIL/BLOCKED por cada uno de los 9 ítems pedidos, con salida literal, y hallazgos R8-NN con severidad, archivo:línea, reproducción y corrección.
- Kill-test: un ítem con veredicto sin salida literal pegada, o un hallazgo sin archivo:línea.

## Alcance
- IN: lectura del diff `origin/dev...54cfb980`, ejecución de tests de `servicios/grupos` contra Postgres real, consultas SQL de reproducción, docs de dominio.
- OUT: corregir código de producto (prohibido por el encargo). Stack completo con Docker si no hay daemon (se declara BLOCKED).
- Ambigüedades: ver INFORME §ambigüedades (a Pablo).

## H1 — Informe de revisión
**CA:** Dado el pedido de 9 verificaciones, cuando se lee INFORME.md, entonces cada una tiene veredicto y evidencia.
**DoD:** `grep -c '^### V' INFORME.md` → 9; rama publicada (`git ls-remote`).
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Descubrimiento: causa raíz vs síntomas (V1) | hechos con ruta | `git grep` pegado en evidencia | HECHO |
| H1.S1.M2 | Rojo→verde con rol real (V2) | 8/8 verde con cambio, rojo sin él | salida gradle en `evidencia/` | HECHO |
| H1.S1.M3 | Concurrencia trabajo×2 + inicio (V3) | reproducción SQL/test | salida en `evidencia/` | HECHO |
| H1.S1.M4 | Zona horaria y bordes (V4) | análisis + prueba | salida en `evidencia/` | HECHO |
| H1.S1.M5 | Regla de negocio N-1 impago (V5) | cita docs | `grep` pegado | HECHO |
| H1.S1.M6 | Visibilidad del trabajo (V6) | comparación con patrón | `grep` pegado | HECHO |
| H1.S1.M7 | Efecto en cuota 1 / eventos (V7) | cita código | `grep` pegado | HECHO |
| H1.S1.M8 | Recorrido real o tramo periodo 2 (V8) | ejecutado o BLOCKED | salida | HECHO |
| H1.S1.M9 | Palabras del reporte vs evidencia (V9) | lista | INFORME | HECHO |
| H1.S1.M10 | INFORME + REPORTE + push | rama publicada | `git ls-remote` | HECHO |

## H2 — Segunda vuelta (pedido de la orquestadora 2026-12-02): EJEC8 H5 `54cfb980..33949ce5`
**CA:** Dado H5 de EJEC8, cuando se lee la sección «Segunda vuelta» del INFORME, entonces cada corrección y cada pregunta de la orquestadora tiene veredicto con salida literal.
**DoD:** sección escrita; evidencias en `evidencia/v2/`; rama publicada (`git ls-remote`).
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Diff de producto H5 leído | archivos y líneas citados | `git diff --stat 54cfb980..33949ce5` | HECHO |
| H2.S1.M2 | `ci_pasos.sh` | FALLOS: ninguno | `v2-ci-pasos.txt` | HECHO |
| H2.S1.M3 | Regresión grupos + aportes `--rerun-tasks` | 0 fallidos | `v2-regresion-resumen.txt` | HECHO |
| H2.S1.M4 | Recorrido real P7 sin endpoint | P7 PASS | `v2-recorrido.txt` | HECHO |
| H2.S1.M5 | Carrera endpoint ‖ consumidor ‖ re-emisión | 3 cuotas, 1 generación | `v2-carrera-resultado.txt` | HECHO |
| H2.S1.M6 | Rechazo y fallo transitorio en Kafka real | comportamiento observado | `v2-rechazo-kafka.txt`, `v2-fallo-transitorio.txt` | HECHO |
| H2.S1.M7 | 3 decimales (mutación) y gherkin vs gate | rojo→verde; gate sin escenarios | `v2-mutacion-3decimales-raw.txt`, `v2-criterios-sin-escenarios.txt` | HECHO |
| H2.S1.M8 | Informe + push | rama publicada | `git ls-remote origin claude/mvp-rev8-apertura-periodo` | HECHO |

## H3 — Tercera pasada (pedido de la orquestadora 2026-12-02): EJEC8 H6 `33949ce5..f9ac75db`
**CA:** Dado H6, cuando se lee «Tercera pasada», entonces R8-13 a R8-17 y las cuatro preguntas tienen veredicto con salida literal.
**DoD:** sección escrita; `evidencia/v3/`; rama publicada.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Diff H6 leído | piezas citadas con línea | `git diff --stat 33949ce5..f9ac75db` | HECHO |
| H3.S1.M2 | Escenario R8-13 de REV8 | cuotas una vez | `v3-r8-13-escenario.txt` | HECHO |
| H3.S1.M3 | Hueco de retención | observado | `v3-hueco-retencion.txt` | HECHO |
| H3.S1.M4 | R8-16 carrera con orden invertido | sin excepciones | `v3-carrera-resultado.txt` | HECHO |
| H3.S1.M5 | Gates: ci_pasos + regresiones `--rerun-tasks` | 0 fallos | `v3-ci-pasos.txt`, `v3-regresion-resumen.txt` | HECHO |
| H3.S1.M6 | Informe + push | rama publicada | `git ls-remote` | HECHO |

## H4 — Cuarta pasada (pedido de la orquestadora 2026-12-02): EJEC8 H7 `f9ac75db..56e5b870`
**CA:** Dado H7, cuando se lee «Cuarta pasada», entonces el hueco, la autorización del endpoint, la idempotencia del re-aviso y la Reversa tienen veredicto con salida literal.
**DoD:** sección escrita; `evidencia/v4/`; rama publicada.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Diff H7 leído | piezas citadas | `git log f9ac75db..56e5b870` | HECHO |
| H4.S1.M2 | Hueco con la reconciliación nueva | recuperado una vez | `v4-r8-18-hueco.txt` | HECHO |
| H4.S1.M3 | Autorización del endpoint | solo SERVICIO_GRUPOS | `v4-authz-cuotas.txt` | HECHO |
| H4.S1.M4 | Reversa en el mayor | espejo y neto 0 | `v4-reversa-mayor.txt` | HECHO |
| H4.S1.M5 | Gates | 0 fallos | `v4-ci-pasos.txt`, `v4-regresion-resumen.txt`, `v4-recorrido.txt` | HECHO |
| H4.S1.M6 | Informe + push | publicado | `git ls-remote` | HECHO |
