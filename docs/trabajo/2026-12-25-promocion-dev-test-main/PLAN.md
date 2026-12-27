# Plan — Promover dev → test → main

- Fecha: 2026-12-25 · Repos: PasanakuBackend (ramas dev, test, main) · Predecesores: `2026-12-25-merge-y-relanzamiento` (11/11), `2026-12-25-promocion-dev-a-main` (S1, PR #972)
- Pedido del usuario (2026-12-25 ~04:50 UTC): «Mergea todo lo que haga falta primero a dev, luego a test y finalmente a prod».
- Resultado observable: `test` contiene a `dev` (al corte) y `main` contiene a `test`, cada salto por PR con CI en verde.
- Kill-test: `git merge-base --is-ancestor origin/dev origin/test` ≠ 0 después de H2, o `git merge-base --is-ancestor origin/test origin/main` ≠ 0 después de H3.

## Hallazgos (04:55 UTC)
- dev: #992 (mío) en verde y en fila después de #989. La otra orquestadora tiene 19 PRs abiertos a dev en revisión (E1–E12, R1–R4) que fusiona F1 en fila.
- test: #1001 (pase de Pablo, rama `pablo/pase-aportaya-20261225`, desde dev 981f64174 + 7 commits de docs del pase con guía, ensayo y vuelta atrás). El autodespliegue del host está detenido: el pase al servidor es manual, con respaldo restaurado antes (GUIA-PASE.md). #961 y #940 no tienen commits que no estén ya en dev o test → quedan superados por la promoción.
- test tiene 13 commits que dev no tiene (evidencias y gemelos del 7–11 dic). El merge dev→test los conserva en test, y test→main los lleva a main.
- main tiene 20 commits de dependabot que ni dev ni test tienen. S1 ya registró que dev tiene sus propias versiones, verificadas en CI.
- Disparadores: push a test → solo `apk-de-prueba.yml` (APK de prueba). Push a main → `ci.yml`, `boveda-y-esquema.yml` y `pages-landing.yml` (publica la landing si cambió `landing/**`). Ningún workflow despliega servicios.

## Alcance
- IN: merge de #992 a dev; #1001 a test; PR dev→test con el resto de dev; cierre de #961/#940 como superados; PR test→main con árbol = test; cierre de #972 como superado.
- OUT: fusionar PRs de la otra orquestadora (los fusiona F1 en su fila); desplegar en el servidor de TEST (manual, con respaldo, lo hace Pablo según GUIA-PASE.md); cerrar los dependabot de main.
- Ambigüedades:
  1. «Todo lo que haga falta a dev»: los 19 PRs de la otra orquestadora siguen en revisión. Supuesto: el corte de la promoción es dev con #989 y #992 adentro; lo que F1 fusione después va en la próxima promoción. Confirmar con el usuario.
  2. Bumps de dependabot que solo están en main: los conflictos se resuelven a favor de test (árbol final de main = test). Confirmar con el usuario.

## H1 — dev al corte
**CA:** Dado el orden de F1, cuando entra #989, entonces #992 entra a dev con CI verde.
**DoD:** `gh api pulls/992` merged=true.
**Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Mergear #992 en su turno | merged=true | `gh api pulls/992 --jq .merged` | HECHO — 587aa91e0, después de #989 (19f4dba49); CI 11 success + 8 skipped, sin rojos (`evidencia/H1.S1.M1-merge-992.txt`) |

## H2 — test contiene a dev
**CA:** Dado dev al corte, cuando se mergean #1001 y el PR dev→test, entonces dev es ancestro de test, sin perder los 13 commits propios de test.
**DoD:** `git merge-base --is-ancestor origin/dev origin/test` = 0 · `git log origin/dev..origin/test` sigue incluyendo 41214aed4 · CI del PR en verde.
**Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Mergear #1001 (pase de Pablo) con CI verde | merged=true | `gh api pulls/1001 --jq .merged` | DESCARTADO — 2026-12-25 05:00 UTC: el usuario mandó el mismo pedido a la orquestadora de brechas (session_017i5ctAPMoR9XYA3eHbvrwZ). Se acordó un solo pase, con toda la tanda adentro, que hace su sesión D1 (session_017i5ct7uoYJBLounR2rYA4U). Esta sesión no fusiona a test ni a main. |
| H2.S1.M2 | Cerrar #961 y #940 como superados, con comentario | state=closed | `gh api pulls/{961,940} --jq .state` | HECHO — los dos closed 2026-12-25 ~04:58 UTC, con comentario (issuecomment-8056460544 y -8056461395); `git log --no-merges <head> --not origin/dev origin/test` vacío en ambos; los pasos posteriores de #940 quedaron anotados en su comentario |
| H2.S1.M3 | PR dev→test (rama desde test + merge de dev) con CI verde, mergeado | dev ancestro de test | `git merge-base --is-ancestor origin/dev origin/test; echo $?` → 0 | DESCARTADO — 2026-12-25 05:00 UTC: el usuario mandó el mismo pedido a la orquestadora de brechas (session_017i5ctAPMoR9XYA3eHbvrwZ). Se acordó un solo pase, con toda la tanda adentro, que hace su sesión D1 (session_017i5ct7uoYJBLounR2rYA4U). Esta sesión no fusiona a test ni a main. |

## H3 — main contiene a test
**CA:** Dado test al día, cuando se mergea el PR test→main, entonces test es ancestro de main y el árbol de main es igual al de test.
**DoD:** `git merge-base --is-ancestor origin/test origin/main` = 0 · `git diff --quiet origin/test origin/main` = 0 · CI del PR en verde.
**Estado:** TODO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Rama desde main + merge de test, árbol = test, PR a main | diff vs test vacío | `git diff --quiet origin/test HEAD; echo $?` → 0 | DESCARTADO — 2026-12-25 05:00 UTC: el usuario mandó el mismo pedido a la orquestadora de brechas (session_017i5ctAPMoR9XYA3eHbvrwZ). Se acordó un solo pase, con toda la tanda adentro, que hace su sesión D1 (session_017i5ct7uoYJBLounR2rYA4U). Esta sesión no fusiona a test ni a main. |
| H3.S1.M2 | CI del PR en verde y merge a main | merged=true | `gh api pulls/<n>` + check-runs | DESCARTADO — 2026-12-25 05:00 UTC: el usuario mandó el mismo pedido a la orquestadora de brechas (session_017i5ctAPMoR9XYA3eHbvrwZ). Se acordó un solo pase, con toda la tanda adentro, que hace su sesión D1 (session_017i5ct7uoYJBLounR2rYA4U). Esta sesión no fusiona a test ni a main. |
| H3.S1.M3 | #972 cerrado como superado (avisando a S1) | state=closed | `gh api pulls/972 --jq .state` | DESCARTADO — 2026-12-25 05:00 UTC: el usuario mandó el mismo pedido a la orquestadora de brechas (session_017i5ctAPMoR9XYA3eHbvrwZ). Se acordó un solo pase, con toda la tanda adentro, que hace su sesión D1 (session_017i5ct7uoYJBLounR2rYA4U). Esta sesión no fusiona a test ni a main. |

## Cambio de dueño (05:00 UTC)
La orquestadora de brechas avisó que dev ya tiene fallas de dinero conocidas: un rescate de inversiones paga con el capital de otra persona (#1004), el fondo de garantía conserva un recargo ya devuelto si el reverso llega antes (#1002) y ningún grupo nuevo queda sellado en transparencia (E10). Además, el esquema borra `grupos.periodo.monto_recaudado`. Con eso, un corte temprano hacia main no es recomendable. El pase completo queda en manos de D1; esta sesión le pasó los hallazgos 1–5 por mensaje.

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Merge a test con el servidor de TEST divergente | ninguno inmediato: el autodespliegue está detenido | el pase al servidor queda con Pablo y su guía |
| Merge a main publica la landing | publicación pública | autorizado por el usuario («finalmente a prod») |
| Fusiones ajenas a dev durante la promoción | CI repetido | corte declarado y coordinado con F1 |
