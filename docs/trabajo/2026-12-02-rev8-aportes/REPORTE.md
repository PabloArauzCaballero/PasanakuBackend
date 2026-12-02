# Reporte — REV-8 sexta pasada (EJEC-8 @ 8d185b3cb)

> **AVANCE: 12 / 12 — 100 %.** Veredicto de la revisión: **FAIL** (0 Alta · 1 Media R8-27 · 1 Baja R8-28; R8-23..R8-26 cerrados). Ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) (H1 = quinta pasada, H2 = sexta) · Rama: `claude/mvp-rev8-apertura-periodo` (solo docs)
- Peldaño: esquema ×2, regresión de aportes (443 verde), `ci_pasos.sh` y ataques corridos por mí contra Postgres 16 real
  (TESTED sobre la rama revisada); R8-27 reproducido.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.* | Quinta pasada (ver historial de git, commit `be715776c`) | — | FAIL, publicado |
| H2.S1.M1 | Esquema aplicado dos veces | `psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql` ×2 | PASS, `evidencia/sexta-esquema-x2.txt` |
| H2.S1.M2 | Regresión aportes 443/443 | `./gradlew --continue --rerun-tasks :servicios:aportes:integrationTest :servicios:aportes:check` | PASS, `evidencia/sexta-regresion-aportes.txt` |
| H2.S1.M3 | Pasos de CI | `bash …/ci_pasos.sh` | PASS «FALLOS: ninguno», `evidencia/sexta-ci-pasos.txt` |
| H2.S2.M1 | Ataques A1–A4 | `./gradlew :servicios:aportes:integrationTest --tests '*CURev8SextaPasadaTest'` | A1/A2/A4 PASS, A3 FAIL → R8-27, `evidencia/sexta-ataques.txt` |
| H2.S2.M2 | Mayor, bitácora, logs, pacto B-58 | `git grep`, `psql`, `git diff` | PASS, `evidencia/sexta-mayor-y-logs.txt` |
| H2.S3.M1 | INFORME publicado | `git push` sin force | PASS |

## A medias
ninguna

## Pendiente
Ninguna de esta revisión. Para EJEC-8: R8-27 (Media) y R8-28 (Baja).

## Evidencia
`evidencia/sexta-esquema-x2.txt`, `sexta-regresion-aportes.txt` (incluye dirigidos), `sexta-ci-pasos.txt`, `sexta-ataques.txt`,
`sexta-mayor-y-logs.txt`, `CURev8SextaPasadaTest.java.txt`. Los archivos sin prefijo son de la quinta pasada.

## No cubierto
Stack de 16 servicios y listener Kafka real no re-corridos; contra-asiento de `nucleo` sin cambios y no re-ejercitado; GRANT
de `svc_aportes` verificado en el esquema, no con el rol en runtime; `grupos` no re-corrido (fuera del rango).

## Desvíos del plan
Dos corridas descartadas y clasificadas: ENVIRONMENT (`generateJooq` sin `BD_URL_ADMIN`) y DATA (base reusada en el ataque).

## Riesgos residuales
R8-27: con un reembolso pendiente, una reversa de `nucleo` deja el pago vigente en `aportes` y el reembolso se puede aprobar
igual (saldo de cuota falso y `reembolso_ejecutado` por plata ya devuelta).

## Decisiones y ambigüedades
R8-27: cuál de los dos arreglos (reversa aplica si el reembolso solo está SOLICITADO, o `aprobar` consulta la no aplicada) —
confirmar con Pablo. R8-25 (aviso/recargo tras la reversa) sigue DECISION_REQUIRED (Pablo).
