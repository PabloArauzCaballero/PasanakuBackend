# Plan — Revisión estricta de `claude/mvp-ejec9-grant-delete` (B-08)

- Fecha: 2026-12-02 · Repos: PasanakuBackend (solo docs) · Predecesor: ejec9 (cabeza `711afde2`)
- Resultado observable: la orquestadora lee en `INFORME.md` un veredicto por ítem (PASS/FAIL/BLOCKED) con salida literal
  reproducida por esta sesión, y hallazgos R9-NN con severidad, archivo:línea, reproducción y corrección.
- Kill-test: un ítem del INFORME sin salida literal propia, o que copie la evidencia de ejec9 sin re-ejecutarla.

## Alcance
- IN: lectura y re-ejecución (generador, aplicación de `sql/`, tests de integración con rol real, consultas a base).
  Pruebas temporales (mutación del guardia, pruebas adversarias) en copia de trabajo, revertidas, guardadas como `.txt`.
- OUT: corregir código de producto, esquema o tests de ejec9. Push solo de `docs/trabajo/2026-12-01-rev9-grant-delete/`.
- Ambigüedades: ninguna al abrir.

## H1 — Informe de revisión
**CA:** Dado el diff ejec9 vs `origin/dev`, cuando se re-ejecutan los 8 ítems del pedido, entonces cada uno tiene veredicto con salida literal.
**DoD:** INFORME.md + evidencia/ en disco y pusheados; mensaje a la orquestadora.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | (1) Clasificar las 4 tablas con DELETE: modelo y uso (91.1.3, 91.4.2, auditoría de `rol_permiso`) | veredicto por tabla con archivo:línea | `grep`/lectura citada en INFORME | HECHO |
| H1.S1.M2 | (2) Guardia del generador aborta con tabla append-only e inexistente | exit≠0 con mensaje | `python3 scripts/generar_ddl.py` con mutación temporal → evidencia | HECHO |
| H1.S1.M3 | (4) Deriva 0 + aplicar ×2 en base existente (dev) y nueva | EXIT=0 ×4, `git diff` vacío tras regenerar | `psql -f sql/aplicar.sql` ×2 ×2 | HECHO |
| H1.S1.M4 | (3) Tests rol real rojo (dev sql) → verde (rama) | rojo con sql de dev, verde con sql de rama | `gradlew … integrationTest --rerun --tests …` | HECHO |
| H1.S1.M5 | (5) ATQ-7: titular ve la suya, otro no, nadie escribe | consultas con rol real | `psql` SET ROLE + test 3/3 | HECHO |
| H1.S1.M6 | (6) Muestra de los 8 ON CONFLICT DO UPDATE | UPDATE concedido y no append-only | `psql has_table_privilege` | HECHO |
| H1.S1.M7 | (7) Bucle infinito de cola_envio y fallo de commit | lectura + caracterización | código citado + test temporal | HECHO |
| H1.S1.M8 | (8) Palabras del reporte vs evidencia | lista de sobre-afirmaciones | INFORME | HECHO |
| H1.S1.M9 | INFORME + REPORTE + push + mensaje | archivos en remoto | `git push` exit 0 | HECHO |
