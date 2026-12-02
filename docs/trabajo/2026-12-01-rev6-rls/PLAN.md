# Plan — REV-6: revisión ultra estricta de EJEC-6 (RLS con rol real en grupos, organizador, cumplimiento, transparencia)

- Fecha: 2026-12-02 · Repos: PasanakuBackend · Rama revisada: `claude/mvp-ejec6-rls-otros-servicios` @ `842a7b16` vs `origin/dev`
- Resultado observable: la orquestadora recibe `INFORME.md` con veredicto PASS/FAIL/BLOCKED por ítem, reproducido (no copiado del REPORTE).
- Kill-test: correr las pruebas nuevas con los arreglos revertidos; si siguen verdes, no prueban nada.

## Alcance
- IN: solo documentos en `docs/trabajo/2026-12-01-rev6-rls/`. Experimentos (mutaciones, ataques) en el árbol local, revertidos y NO commiteados.
- OUT: corregir código de producto, `plataforma/`, `sql/`.

## H1 — Revisión reproducida
**CA:** Dado el head 842a7b16, cuando se ejecutan los 8 ítems del encargo, entonces cada uno tiene veredicto con comando y salida literal.
**DoD:** `INFORME.md` escrito; salidas en `evidencia/`; push a `claude/mvp-rev6-rls`.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Ataques a CU-75/CU-03 (cambiar id) | ataque ejecutado con rol real | `gradlew ... --tests <ataque>` salida | HECHO |
| H1.M2 | Tests nuevos fallan sin el arreglo / con mutación | rojo observado | salida de gradle | HECHO |
| H1.M3 | Caminos OK (≥5) con rol real | tests verdes reproducidos | salida de gradle | HECHO |
| H1.M4 | Control negativo sin contexto | 0 filas reproducido | salida | HECHO |
| H1.M5 | Diff vs alcance | sin plataforma/ ni sql/ | `git diff --name-only` | HECHO |
| H1.M6 | Regresión 4 módulos | 0 fallos | salida gradle | HECHO |
| H1.M7 | Propuesta de base | análisis con riesgos | lectura + chequeo | HECHO |
| H1.M8 | Palabras del reporte vs evidencia | discrepancias listadas | — | HECHO |
| H1.M9 | INFORME + push + aviso | push OK | `git push` | HECHO (ver REPORTE) |
