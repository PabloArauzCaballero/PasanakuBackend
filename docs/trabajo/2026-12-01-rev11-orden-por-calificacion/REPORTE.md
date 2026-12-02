# Reporte — REV11 · Revisión de EJEC11 (orden de cobro por calificación)

> **AVANCE: 12 / 12 — 100 %.** (de la revisión). **Veredicto sobre EJEC11 @ `182ac0df`: PASS con observaciones** —
> R11-00/02/03/04/06/07/08 cerrados; quedan 4 Nit técnicos y R11-01/R11-05 como `DECISION_REQUIRED` de Pablo. Ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev11-orden-por-calificacion` (solo `docs/`)
- Revisado: `claude/mvp-ejec11-orden-por-calificacion` @ `ec2f89be` (base `54cfb980`).
- Peldaño de esta revisión: **TESTED** sobre `ec2f89be` — pruebas reproducidas con rol real y pruebas propias con el
  cliente HTTP real; sin stack completo (ver No cubierto).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Dirigidos + regresión `--rerun-tasks` reproducidos | `./gradlew --rerun-tasks …` | dirigidos PASS; regresión **FAIL** (R11-00) · `evidencia/i1-*.txt` |
| H1.S1.M2 | Casos borde del orden | `--tests *CU999RevisionR11*` (prueba propia temporal) | PASS · `evidencia/i2-i5-pruebas-propias.txt` |
| H1.S1.M3 | Privacidad: API, eventos, logs, base | pruebas + `psql` | API/eventos PASS; base sin RLS (R11-03) · `evidencia/i3-*.txt` |
| H1.S1.M4 | Servicio a servicio | web tests + lectura | PASS; R11-02 (autorización después de la llamada) |
| H1.S1.M5 | Transparencia apagada/lenta y reintento | prueba propia con cliente HTTP real | PASS (327 ms / 3084 ms → AP-CU137-01, sin cambios; vuelve con 1 llamada) |
| H1.S1.M6 | Puntaje vigente y fusión con EJEC-9 | `git merge --no-commit 86e6e903` (worktree descartable) | PASS + conflicto textual (R11-10) · `evidencia/i6-fusion-ejec9.txt` |
| H1.S1.M7 | A6 y consumidores | `git grep` | FAIL de rótulo de contrato (R11-04) · `evidencia/i7-consumidores.txt` |
| H1.S1.M8 | `ci_pasos.sh` | `bash ci_pasos.sh` | `FALLOS: ninguno` · `evidencia/i8-ci-pasos.txt` |
| H1.S1.M9 | Reporte de EJEC11 vs evidencia | lectura cruzada | FAIL parcial (INFORME ítem 9) |
| H1.S1.M10 | INFORME, REPORTE, push y aviso a la orquestadora | `git push`, `send_message` | push rc 0 |
| H1.S1.M12 | Tercera pasada hasta `182ac0df` | regresión + propias + `ci_pasos.sh` en worktree | regresión PASS, `FALLOS: ninguno`, 7 hallazgos cerrados · `evidencia/r3-*.txt` |
| H1.S1.M11 | Re-revisión hasta `c5c62944` (pedido de la orquestadora) | regresión `--rerun-tasks` + pruebas propias + `ci_pasos.sh` en worktree | regresión PASS, R11-00 cerrado, resto sin cambios · `evidencia/r2-*.txt` |

## A medias
Ninguna.

## Pendiente
Ninguna de la revisión. Para EJEC11: corregir R11-00 a R11-08 y que Pablo decida R11-01, R11-05 (A3/A7) y R11-09.

## Evidencia
Índice en `evidencia/`: `i1-dirigidos.txt`, `i1-regresion.txt`, `i2-i5-pruebas-propias.txt`, `i3-aplicar-local.txt`,
`i3-quien-lee-la-foto.txt`, `i3-logs-eventos.txt`, `i6-fusion-ejec9.txt`, `i7-consumidores.txt`, `i8-ci-pasos.txt`,
`ci_pasos.sh.txt`, `fuentes/CU999RevisionR11Test.java.txt`, `fuentes/CU999RevisionR11CaidaRealTest.java.txt`.
```text
> Task :servicios:grupos:testBarrido FAILED
Expecting empty but was: ["test/java/bo/aportaya/grupos/CU20Test.java  303 lineas (limite 300)"]
BUILD FAILED in 2m 53s · rc=1     (tests: grupos 129/180/359, transparencia 27/55/150, 0 fallos)
```

## No cubierto
- Stack completo (gateway, identidad con token de servicio real, Kafka) y traza `correlationId` entre servicios.
- 422 HTTP de `/inicio` con transparencia caída; apertura del circuito; compilación de `apps/movil` con el cliente nuevo.

## Desvíos del plan
- `generateJooq` necesita base viva: se aplicó `sql/aplicar.sql` de `ec2f89be` en una base local `rev11` (rc 0) y se
  usó `BD_URL_ADMIN`. Docker no estaba corriendo: se levantó `dockerd` para Testcontainers.
- Las pruebas propias tuvieron que llamarse `CU*Test` (filtro de `integrationTest`); se borraron del árbol al terminar.

## Riesgos residuales
- Ninguno introducido por la revisión (solo `docs/`).

## Decisiones y ambigüedades
- Severidad de R11-01 (Alta) y R11-05 (Media) es criterio del revisor: ambas dependen de una decisión de Pablo.
