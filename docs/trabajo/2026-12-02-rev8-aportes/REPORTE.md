# Reporte — REV-8 quinta pasada (EJEC-8 @ 28b13bad)

> **AVANCE: 6 / 6 — 100 %.** Veredicto de la revisión: **FAIL** (0 Alta · 2 Media · 2 Baja). Ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev8-apertura-periodo` (solo docs)
- Peldaño: regresión aportes+grupos y CI corridos (TESTED sobre la rama revisada); ataque R8-23 reproducido contra Postgres real.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Esquema aplicado dos veces | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | PASS, `evidencia/esquema-x2.txt` |
| H1.S1.M2 | Regresión aportes (433) y grupos (686) | `./gradlew --continue --rerun-tasks … integrationTest … check` | PASS, `evidencia/regresion-aportes-grupos.txt` |
| H1.S1.M3 | Pasos de CI | `bash …/ci_pasos.sh` | PASS «FALLOS: ninguno», `evidencia/ci-pasos.txt` |
| H1.S2.M1 | Ataques P-22 | prueba de carrera + consultas | R8-23 reproducida, `evidencia/r8-23-carrera-reembolso-reversa.txt` |
| H1.S2.M2 | Contrato B-58 vs EJEC-12 | `git show` de pactos y lector | compatibles; R8-26 Baja |
| H1.S3.M1 | INFORME publicado | `git push` sin force | PASS |

## A medias
ninguna

## Pendiente
ninguna de esta revisión. Para EJEC-8: R8-23 y R8-24 (Media), R8-25 y R8-26 (Baja).

## Evidencia
Índice en `evidencia/`: `esquema-x2.txt`, `regresion-aportes-grupos.txt`, `cu14-dirigidos.txt`, `ci-pasos.txt`,
`mayor-append-only.txt`, `r8-23-carrera-reembolso-reversa.txt`, `CURev8CarreraReembolsoReversaTest.java.txt`.

## No cubierto
Recorrido del stack de 16 servicios no re-corrido (se usó la evidencia de EJEC-8); `nucleo-financiero` no re-revisado.

## Desvíos del plan
Dos corridas de regresión descartadas y clasificadas (ENVIRONMENT sin Docker; DATA por base reusada). Se levantó `dockerd` y
se recreó la base.

## Riesgos residuales
R8-23 (saldo de cuota mal y reembolso ejecutable sobre pago reversado) y R8-24 (discrepancia sin registro) quedan abiertos.

## Decisiones y ambigüedades
R8-25: si la reversa debe avisar a la persona y si corresponde recargo inmediato — DECISION_REQUIRED (Pablo).
