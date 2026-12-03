# Plan — REV-19 tercera pasada (EJEC-19c, R19-07)

- Fecha: 2026-12-03 · Repos: PasanakuBackend (solo lectura de la rama revisada) · Predecesor: REV-19 2.ª pasada
- Resultado observable: INFORME.md con veredicto de la 3.ª pasada arriba, respaldado por ejecución propia.
- Kill-test: un camino que escriba EN_MORA sin `aportes.cuota_en_mora`, o dos avisos para una cuota.

## Alcance
- IN: rama `claude/mvp-ejec19-p16-periodo-con-impagas` @ 14573ba61 (en worktree local, sin commitear allí); pruebas
  propias copiadas a `tercera-pasada/pruebas/`; evidencia; INFORME.md.
- OUT: modificar la rama revisada, dev/test/main/nice-mayer, PRs.

## H1 — Revisión
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | Inventario de escrituras de EN_MORA (Java, SQL, triggers/funciones de la base) | lista completa con ruta | grep + consulta a pg_proc/pg_trigger pegadas | HECHO |
| H1.M2 | Concurrencia movimiento × vencimiento (dos órdenes) contra Postgres real | 1 aviso, 1 marca por cuota | `gradlew :servicios:aportes:integrationTest --tests CU21R19TerceraPasadaTest` → 6/6 (ver pruebas-propias.txt) | HECHO |
| H1.M3 | Rollback por publicación rota en compensación/reembolso | nada queda | idem | HECHO |
| H1.M4 | Mora por movimiento no toca importes ni mayor ni sanciona | importes = movimiento; sin privilegios fuera | idem | HECHO |
| H1.M5 | Regresión aportes+garantia --rerun-tasks, testBarrido, esquema ×2, ci_pasos 15/15 | todo verde | salidas en `tercera-pasada/` | HECHO |
| H1.M6 | INFORME.md tercera pasada + push | primera línea VEREDICTO | `git push` sin force | HECHO |
