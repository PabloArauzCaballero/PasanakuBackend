# Plan — REV-20 · revisión independiente de EJEC-20 (`aportes.periodo_recaudado`)

- Fecha: 2026-12-03 · Repo: PasanakuBackend · Rama: `claude/mvp-rev20-periodo-recaudado` (desde `origin/claude/mvp-ejec20-periodo-recaudado` @ af1a51cfa)
- Revisado: `origin/claude/mvp-ejec20-periodo-recaudado` contra `origin/claude/nice-mayer-29szbv`. La rama revisada NO se modifica.
- Resultado observable: `INFORME.md` con veredicto y hallazgos R20-nn respaldados por ejecución propia.
- Kill-test: un ataque propio que produzca 0 o >1 avisos para una sola transición, o un aviso que sobreviva a un rollback.

## Alcance
- IN: pruebas de ataque propias (solo archivos nuevos de test en esta rama), lectura de código, regresión, gates, E2E con Kafka real si es posible.
- OUT: corregir el código revisado (se reporta, no se arregla); tocar dev/test/main/nice-mayer; PRs.

## H1 — Revisión
**CA:** Dado el diff de EJEC-20, cuando se ejecutan ataques propios y la regresión, entonces cada hallazgo tiene evidencia literal.
**DoD:** salidas en `evidencia/`, `INFORME.md` con primera línea de veredicto.
**Estado:** HECHO (revisión); veredicto FAIL

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| R.M1 | Reproducir dirigidos + contrato productor de EJEC-20 | verdes | `integrationTest --tests '*CU21PeriodoRecaudadoTest*' contractTest --rerun-tasks` | HECHO (evidencia/r01) |
| R.M2 | Ataques propios: atomicidad (rollback), ráfaga N concurrentes, webhook doble concurrente, reversa concurrente | cada ataque con resultado | `integrationTest --tests '*Rev20AtaquesTest*'` | HECHO (evidencia/r02) |
| R.M3 | Productor→sobre→consumidor real (E2E Kafka si se puede) | el consumidor de entregas lee lo que aportes publica | e2e propio | HECHO (evidencia/r03; consumidor solo el lector, no la saga viva) |
| R.M4 | Regresión aportes y entregas `--rerun-tasks` + testBarrido | verde | gradle | HECHO (evidencia/r04; r05 hallazgo desembolso) |
| R.M5 | `ci_pasos.sh` 15/15 | 15/15 | bash | HECHO (evidencia/r06) |
| R.M6 | INFORME.md | escrito | archivo | HECHO (INFORME.md) |
