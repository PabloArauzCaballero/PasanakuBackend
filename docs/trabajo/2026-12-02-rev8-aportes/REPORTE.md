# Reporte — REV-8 séptima pasada (EJEC-8 @ edf298c41)

> **AVANCE: 18 / 18 — 100 %.** Veredicto de la revisión: **PASS** (0 Alta · 0 Media · 2 Baja: R8-28 parcial, R8-29 nuevo; R8-27 cerrado). Ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) (H1 = quinta pasada, H2 = sexta, H3 = séptima) · Rama: `claude/mvp-rev8-apertura-periodo` (solo docs)
- Peldaño: esquema ×2, regresión de aportes (449 verde), `ci_pasos.sh` y ataques A1–A7 corridos por mí contra Postgres 16 real
  (TESTED sobre la rama revisada, con dos transacciones reales en los ataques de concurrencia).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.* | Quinta pasada (commit `be715776c`) | — | FAIL, publicado |
| H2.* | Sexta pasada (commit `a18c52377`) | — | FAIL (R8-27), publicado |
| H3.S1.M1 | Esquema aplicado dos veces | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | PASS exit=0 ×2, 463 tablas, `evidencia/septima-esquema-x2.txt` |
| H3.S1.M2 | Regresión aportes 449/449 | `./gradlew --continue --rerun-tasks :servicios:aportes:integrationTest :servicios:aportes:check` | PASS, `evidencia/septima-regresion-aportes.txt` |
| H3.S1.M3 | Pasos de CI | `bash docs/trabajo/2026-12-01-ejec8-apertura-periodo/evidencia/ci_pasos.sh` | PASS «FALLOS: ninguno», `evidencia/septima-ci-pasos.txt` |
| H3.S2.M1 | Ataques A1–A7 | `./gradlew :servicios:aportes:integrationTest --tests '*CURev8SeptimaPasada*'` | 7/7 PASS (A3 incluido), `evidencia/septima-ataques.txt` |
| H3.S2.M2 | Mayor, logs, privilegios, pacto B-58 | `git diff`/`git grep`/`psql` | PASS, `evidencia/septima-mayor-y-logs.txt` |
| H3.S3.M1 | INFORME publicado | `git push` sin force | PASS |

## A medias
ninguna

## Pendiente
Ninguna de esta revisión. Para EJEC-8 (no bloquean el PASS): R8-28 (Baja, parcial) y R8-29 (Baja); O-1 a decidir con Pablo.

## Evidencia
`evidencia/septima-esquema-x2.txt`, `septima-regresion-aportes.txt` (incluye dirigidos), `septima-ci-pasos.txt`,
`septima-ataques.txt` (incluye la corrida descartada DATA), `septima-mayor-y-logs.txt`, `CURev8SeptimaPasadaTest.java.txt`.
Los `sexta-*` y los sin prefijo son de pasadas anteriores.

## No cubierto
Stack de 16 servicios, listener Kafka real y endpoint HTTP de aprobación no ejercitados (ataques sobre los casos de uso);
contra-asiento real de `nucleo` no generado en esta pasada (verificado por privilegios y triggers); servicio con su rol
`svc_aportes` no ejercitado; regresión de `grupos` no re-corrida (el rango no la toca). Detalle en el INFORME.

## Desvíos del plan
ninguno

## Riesgos residuales
R8-29: el caso NO_REVERTIBLE por reembolso SOLICITADO no tiene salida dentro del sistema (cuota PAGADO con la plata ya
devuelta, registrada en bitácora). O-1: reembolso ejecutado + reversa posterior de `nucleo` duplicaría la salida si alguien
consume `aportes.reembolso_ejecutado` (hoy nadie).

## Decisiones y ambigüedades
- R8-29 Baja (no sale plata de más). Si un SOLICITADO debe seguir bloqueando la reversa: DECISION_REQUIRED, confirmar con Pablo.
