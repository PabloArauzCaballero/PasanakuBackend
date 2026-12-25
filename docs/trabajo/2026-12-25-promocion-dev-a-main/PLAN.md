# Plan — Promover dev a main

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (rama `main`) · Predecesor: `2026-12-25-s1-ci-filas` (diagnóstico: main roja sola por openapi-generator 7.28.0)
- Pedido: el usuario eligió «Promover dev a main» como remedio de main (2026-12-25).
- Resultado observable: hay un PR a `main` cuyo árbol es idéntico al de `dev`, con CI en verde (o cada rojo con su causa), listo para que el usuario confirme el merge.
- Kill-test: `git diff origin/dev <rama-de-promoción>` no vacío, o un check en `failure` causado por el código.

## Hallazgos
- `git merge-base origin/main origin/dev` = 35f30bdb (con historial completo; el clon superficial no lo mostraba).
- `dev` tiene 6318 commits que `main` no; `main` tiene 40 que `dev` no: 20 commits de dependabot (bumps de gradle, yarn, pub y acciones) y sus 20 merges. Sin trabajo humano exclusivo de main.
- `main` no está protegida (`gh api branches/main` → protected=false).
- Merge a `main` dispara `pages-landing.yml` (push a main con cambios en `landing/**`): **publica la landing**. También corre «Punta a punta — solo en main».

## Alcance
- IN: rama `claude/promocion-dev-a-main-20261225` desde `origin/main` con merge de `origin/dev`; conflictos resueltos a favor de dev (el árbol final = dev); PR a main; lectura de su CI.
- OUT: hacer el merge a main sin confirmación explícita del usuario (publica la landing y es la rama de producción); force-push o reset de main; pasar por `test` (#940, #961 siguen como están); cerrar los PR de dependabot (lo decide el usuario después).
- Ambigüedades: (1) el flujo habitual es dev → test → main; el usuario pidió dev → main directo. Supuesto: se respeta el pedido; test queda atrás de main. (2) Los 20 bumps de dependabot de main se pierden: dev tiene sus propias versiones, verificadas en CI. Confirmar con el usuario al mergear.

## H1 — PR de promoción listo
**CA:** Dado main roja, cuando se abre el PR de promoción, entonces su árbol es idéntico al de dev y su CI no tiene rojos de código.
**DoD:** `git diff --quiet origin/dev HEAD` exit 0 · check-runs del PR pegados.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Rama desde main con merge de dev, árbol = dev | sin diff contra dev | `git diff --quiet origin/dev HEAD; echo $?` → 0 + `git merge-base --is-ancestor origin/main HEAD` → 0 | HECHO (`evidencia/H1.S1-rama-y-pr.txt`: dceb31b4, padres main 38e5fe97 + dev a1839f59; diff vs dev rc=0; main ancestro rc=0) |
| H1.S1.M2 | Push y PR a main | PR abierto | `gh api pulls/<n>` | HECHO — PR #972 (`evidencia/H1.S1-rama-y-pr.txt`) |
| H1.S1.M3 | CI del PR leído | check-runs con causa por rojo | `gh api commits/<sha>/check-runs` → `evidencia/` | EN CURSO — CI de #972 corriendo; falta leer los check-runs del HEAD dceb31b4 |
| H1.S1.M4 | Merge a main | main = dev | confirmación del usuario + `gh api pulls/<n>/merge` | TODO — DECISION_REQUIRED: el merge publica la landing y saltea test; lo confirma el usuario después de ver el CI |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El merge publica la landing | publicación pública no revisada | merge solo con confirmación explícita |
| Algún entorno de producción despliega desde main | despliegue no previsto | se pregunta al usuario antes del merge |
| CI del PR rojo por infraestructura | no se puede afirmar verde | causa por check, sin maquillar |
