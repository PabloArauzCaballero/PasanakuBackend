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

## H2 — Segunda pasada (tras EJEC-20b, `origin/claude/mvp-ejec20-periodo-recaudado` @ 5bcc340d2)
- Alcance: SOLO lo de EJEC-20/20b (`git diff origin/claude/mvp-ejec10-entregas-stepup...origin/claude/mvp-ejec20-periodo-recaudado`). La rama revisada no se modifica; esta rama se sigue sin force.
- Kill-test: una orden de desembolso que nace con el periodo con faltante según `aportes`, o con `aportes` caído.

**CA:** Dado el fix de R20-01/R20-06, cuando se ejecutan ataques propios contra PostgreSQL real, entonces cada afirmación del INFORME tiene salida literal.
**DoD:** salidas en `evidencia/s2-*`, INFORME.md con la segunda pasada arriba y primera línea de veredicto.
**Estado:** HECHO (revisión); veredicto PASS

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| R2.M1 | Esquema ×2 + humo sobre base vacía | exit 0 ×2, humo 0 FALLA | `psql -f sql/aplicar.sql` ×2 | HECHO (evidencia/s2-01) |
| R2.M2 | Dirigidos de EJEC-20b (CU28RecaudoVigente, CU28Rev20 invertido, CU19/CU21 recaudo) | verdes | `integrationTest --tests …` | HECHO (evidencia/s2-02) |
| R2.M3 | Ataques propios: carrera reversa↔desembolso real, reversa entre lectura y escritura, idempotencia, aportes caído/excepción, asientos | cada ataque con resultado | `integrationTest --tests '*Rev20b*'` | HECHO (evidencia/s2-03) |
| R2.M4 | Contrato: productor (aportes contractTest) y consumidor (entregas adaptador/contrato), openapi aditivo | verdes + diff aditivo | gradle + diff | HECHO (evidencia/s2-06) |
| R2.M5 | Regresión aportes+entregas+núcleo `--rerun-tasks` + testBarrido | 0 fallos | gradle | HECHO (evidencia/s2-04; 2 rojos propios de REV-20 explicados) |
| R2.M6 | `ci_pasos.sh` 15/15 sobre la rama revisada | 15/15 | bash | HECHO (evidencia/s2-05) |
| R2.M7 | INFORME.md segunda pasada | escrito | archivo | HECHO (INFORME.md) |
