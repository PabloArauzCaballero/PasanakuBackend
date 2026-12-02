# Plan — REV-12 3.ª pasada (revisión de EJEC-12 @ 5c8a01621)

- Fecha: 2026-12-02 · Repo: PasanakuBackend · Predecesor: [2.ª pasada](../2026-12-01-rev12-notificaciones/INFORME.md)
- Resultado observable: INFORME.md con veredicto en la primera línea y hallazgos por severidad con archivo:línea.
- Kill-test: regresión o `ci_pasos.sh` en rojo sobre 5c8a01621, o un hallazgo Alta/Media reproducido.

## Alcance
- IN: lo nuevo de `f5a42e159..5c8a01621` (R12-14/15/16/17, B-58 pacto v2, avisos con rótulo); doble vs productor de
  `claude/mvp-ejec8-apertura-periodo`; regresión de notificaciones + comun-mensajeria; `ci_pasos.sh`.
- OUT: código de producción y la rama de EJEC-12 (no se tocan). Las BLOQUEADO (DECISION_REQUIRED, D-5): solo se
  verifica que fallen cerrado.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| M1 | Leer el diff nuevo y comparar doble/productor campo a campo | tabla en INFORME §2 | `git show` de ambos | HECHO |
| M2 | Regresión `--rerun-tasks` de los módulos tocados | salida pegada | `./gradlew ...` | HECHO |
| M3 | `ci_pasos.sh` | `FALLOS:` pegado | `bash ci_pasos.sh` | HECHO |
| M4 | Repro con rol real del respaldo R12-15 | salida pegada | prueba temporal, borrada | HECHO |
| M5 | INFORME con veredicto | primera línea | push | HECHO |
