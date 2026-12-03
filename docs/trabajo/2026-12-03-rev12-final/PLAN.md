# Plan — REV-12 final · EJEC-12 @ `fcb6d6b0d` (relevos g y h)

- Fecha: 2026-12-03 · Repos: PasanakuBackend (solo `docs/` en esta rama) · Predecesor: REV-12 4.ª pasada
  (`origin/claude/mvp-rev12-notificaciones` @ `435fb0e62`, PASS sobre `735fa3136`)
- Resultado observable: un INFORME con veredicto PASS|FAIL reproducido por la revisora sobre lo nuevo de los relevos g
  (D-16) y h (D-15), con evidencia literal.
- Kill-test: una roja en la regresión de notificaciones/aportes/entregas/identidad con `--rerun-tasks`, en `testBarrido`
  o en `ci_pasos.sh`; una fila de bandeja duplicada por reintento o entrega doble; PII en log/bandeja.

## Alcance
- IN: diff `nice-mayer...ejec12`, foco `8635dd8e4..fcb6d6b0d` (D-15) y `ba3e31831..8635dd8e4` (D-16); comun-web
  (Traza.normalizar, logback); cierre de R12-01..R12-21 de las pasadas anteriores.
- OUT: modificar la rama revisada, dev/test/main/nice-mayer, PRs. Las pruebas temporales de la revisora viven en un
  worktree aparte y se borran.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| M1 | Lectura de D-15 (DespachoDeAviso, NotificacionRepositorio, CU80PuertasTest) | hallazgos con ruta:línea | INFORME §D-15 | HECHO |
| M2 | Lectura de D-16 (ClienteDelDueno, AvisosConsultados, adaptadores, consumidor) | idem | INFORME §D-16 | HECHO |
| M3 | Regresión notificaciones `--rerun-tasks` (incl. testBarrido) | 0 rojas | `gradlew :servicios:notificaciones:{test,webTest,integrationTest,testBarrido} --rerun-tasks` | HECHO |
| M4 | Idempotencia de bandeja propia (reintento + entrega doble) | 1 fila | prueba temporal de la revisora | HECHO |
| M5 | CU80PuertasTest: control con la aserción vieja | la vieja cae con el código nuevo y la nueva cae con el viejo | corrida | HECHO |
| M6 | Regresión comun-web + aportes + entregas + identidad `--rerun-tasks` | 0 rojas | gradle | HECHO |
| M7 | `ci_pasos.sh` | 15/15 exit 0 | `bash docs/.../ci_pasos.sh` | HECHO |
| M8 | INFORME + REPORTE | veredicto en 1.ª línea | archivo | HECHO |

---

## Pasada sobre EJEC-12i (EJEC-12 @ `75a5d4429`, 2026-12-03)

- Resultado observable: el INFORME abre con el veredicto de esta pasada, reproducido por la revisora.
- Kill-test: con PUSH y CORREO viables, un hecho de D-16 con `envios_externos=2`; el respaldo que sale sin que el primero
  falle; más de una fila de bandeja; una roja en la regresión, `testBarrido` o `ci_pasos.sh`.
- IN: `fcb6d6b0d..75a5d4429` (R12-22..R12-25); OUT: modificar la rama revisada, dev/test/main/nice-mayer, PRs.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| I1 | Re-ejecutar `CU80CadenaDeRespaldoD16Test` con PostgreSQL real | 5/5 | `gradlew …integrationTest --tests "*CU80CadenaDeRespaldoD16Test*" --rerun-tasks` | HECHO |
| I2 | Prueba propia para romper R12-22 (concurrencia, entregado, fallo, ambos fallan, sorteo, entrega, recordatorio) | 1 externo, respaldo solo ante fallo, bandeja 1 | `--tests "*CURev12iRompeD16Test*"` (worktree aparte, borrada) | HECHO (R12-26 nuevo) |
| I3 | Regresión notificaciones `--rerun-tasks` (test, webTest, integrationTest, contractTest, sagaTest, testBarrido) | 0 rojas | gradle | HECHO 278/0 |
| I4 | Traza y máscara de PII (comun-web) + diff de plataforma | verde; diff vacío | gradle + git diff | HECHO |
| I5 | `ci_pasos.sh` | 15/15 | `bash docs/.../ci_pasos.sh` | HECHO |
| I6 | INFORME + REPORTE | veredicto en 1.ª línea | archivo | HECHO |
