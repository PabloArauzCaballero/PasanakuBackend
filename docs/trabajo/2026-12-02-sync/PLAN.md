# Plan — SYNC de ramas en revisión contra nice-mayer

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend · Predecesor: ninguno
- Resultado observable: cada rama en revisión (ejec10, ejec8, ejec11) queda con nice-mayer mezclado y en verde, o con su lista de conflictos declarada.
- Kill-test: `git merge-tree` de la rama empujada contra nice-mayer muestra conflictos, o ci_pasos/regresión en rojo.

## Alcance
- IN: merge --no-ff de nice-mayer en las 3 ramas; ci_pasos + regresión del servicio; push sin force solo si verde; merge-tree por pares (+ ejec7, ejec12); reporte.
- OUT: resolver conflictos, rebase, force, tocar dev/test/main/nice-mayer, PR, tests.
- Ambigüedades: ninguna.

## H1 — Sincronización
**CA:** Dado nice-mayer, cuando se mezcla en cada rama, entonces la rama limpia y verde queda empujada y las conflictivas quedan intactas con su lista.
**DoD:** salidas en `evidencia/` y REPORTE.md.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Merge en ejec10 | limpio→empujar / conflicto→abort + lista | `git merge --no-ff` exit | HECHO (conflicto, abortado) |
| H1.S1.M2 | Merge en ejec8 + ci_pasos + regresión aportes + push | verde y empujado | `ci_pasos.sh` FALLOS ninguno; gradle BUILD SUCCESSFUL; push sin force | HECHO |
| H1.S1.M3 | Merge en ejec11 | limpio→empujar / conflicto→abort + lista | `git merge --no-ff` exit | HECHO (conflicto, abortado) |
| H1.S2.M1 | merge-tree por pares | lista de choques por par | `git merge-tree --write-tree --name-only` | HECHO |
| H1.S3.M1 | Reporte en claude/mvp-sync | primera línea SYNC | push sin force | HECHO |
