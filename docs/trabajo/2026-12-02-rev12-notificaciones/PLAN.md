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

## 4.ª pasada — revisión de EJEC-12 @ 735fa3136 (H9)

- Resultado observable: sección «4.ª pasada» en INFORME.md con veredicto nuevo en la primera línea.
- Kill-test: un rojo en las 10 corridas de `ColaMuertaSinAutoCreateKafkaTest`, en la regresión o en `ci_pasos.sh`; o
  un timeout subido / reintento / aserción debilitada en el diff `5c8a01621..735fa3136`.
- IN: diff `5c8a01621..735fa3136` (R12-18, R12-20, R12-21 a/b, R12-19 registrado). OUT: código de producción y rama de
  EJEC-12 (no se tocan); las BLOQUEADO por D-5 no son defecto.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| P4.M1 | Diff de H9 contra la causa demostrada en §3; sin timeouts/reintentos/aserciones tocados | tabla en INFORME §4.1 | `git diff 5c8a01621 735fa3136` | HECHO |
| P4.M2 | `ColaMuertaSinAutoCreateKafkaTest` ×10 `--rerun-tasks` | 10/10 verdes pegadas | `./gradlew :plataforma:comun-mensajeria:test --tests ... --rerun-tasks` ×10 | HECHO |
| P4.M3 | Regresión entera de notificaciones + comun-mensajeria `--rerun-tasks` | 0 fallos pegados | `./gradlew {...}:{check,test,...} --rerun-tasks --continue` | HECHO |
| P4.M4 | `ci_pasos.sh` | 15 pasos exit=0 | `COLA=3 bash ci_pasos.sh` | HECHO |
| P4.M5 | Control rojo de R12-21b (mutación temporal en worktree aparte, revertida) | la prueba nueva falla sin el arreglo | `./gradlew :servicios:notificaciones:test --tests '*CU80CanalesTest*'` | HECHO |
| P4.M6 | INFORME 4.ª pasada + push sin force | veredicto en línea 1 | `git push origin claude/mvp-rev12-notificaciones` | HECHO |
