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
**Estado:** DESCARTADO — reemplazado por la promoción vía test (ver H1.S1.M4)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Rama desde main con merge de dev, árbol = dev | sin diff contra dev | `git diff --quiet origin/dev HEAD; echo $?` → 0 + `git merge-base --is-ancestor origin/main HEAD` → 0 | HECHO (`evidencia/H1.S1-rama-y-pr.txt`: dceb31b4, padres main 38e5fe97 + dev a1839f59; diff vs dev rc=0; main ancestro rc=0) |
| H1.S1.M2 | Push y PR a main | PR abierto | `gh api pulls/<n>` | HECHO — PR #972 (`evidencia/H1.S1-rama-y-pr.txt`) |
| H1.S1.M3 | CI del PR leído | check-runs con causa por rojo | `gh api commits/<sha>/check-runs` → `evidencia/` | HECHO — dceb31b4: «Detectar impacto del cambio» failure por `sin_capturas.sh` (328 capturas de dev contadas como nuevas respecto de main) y 15 jobs skipped por depender de él (`evidencia/H1.S1.M3-ci-dceb31b4.txt`) |
| H1.S1.M5 | (descubierta en CI) `sin_capturas.sh` no cuenta como nuevas las capturas que ya están en `origin/dev` | en #972 el candado da OK; un PR que agrega una captura que dev no tiene sigue fallando; un PR a dev se comporta igual que antes | corridas locales del script: promoción → exit 0 · captura sintética nueva → exit 1 · rama desde dev con captura → exit 1 | HECHO (`evidencia/H1.S1.M5-pruebas-sin-capturas.txt`: promoción 328 → exit 0; + PNG nuevo → exit 1; PR a dev con PNG → exit 1 igual que antes; golden → 0). Commit 19899620, PR #973 a dev |
| H1.S1.M6 | El arreglo llega a dev (PR) y a #972 (merge de esa rama) | #972 con CI completo, no skipped | check-runs del nuevo HEAD de #972 | DESCARTADO — mismo motivo que H1.S1.M4: #972 no se sigue. Lo que quedó demostrado: el árbol de 576a385b es el de dev; OSV, Trivy y bootJar en verde; el único rojo de código fue el intermitente del CU-10 (H1.S1.M7), arreglado por la orquestadora en #992. Sin leer: los jobs de iOS de la última corrida |
| H1.S1.M7 | (descubierta en CI) Fallo de CU10ConsultaConcurrenciaTest en «Los cinco corredores» clasificado con reproducción | causa demostrada o hipótesis con evidencia; clase de fallo | corridas locales de la clase y de la suite + logs de hilos | HECHO — TEST_BUG de aislamiento que ya está en dev: clase 8/8 verde, suite 1/2 roja con el mismo síntoma en CU10SimulacionEscenariosTest; hilos `scheduling-*` de contextos Spring en caché sobre la misma base (`evidencia/H1.S1.M6-cu10-intermitente.txt`). Arreglo fuera del alcance (servicios/nucleo-financiero) |
| H1.S1.M4 | Merge a main | main = dev | confirmación del usuario + `gh api pulls/<n>/merge` | DESCARTADO — 2026-12-25 04:55 UTC: reemplazado por la promoción vía test (dev → test → main). Lo decidió el usuario: primero lo informó la orquestadora (session_017i5ctAEDt2njtvsXwxvau4) y después el usuario lo confirmó en esta sesión («Sí, vía test»). Los pases a test y a main los hace la sesión D1 de la orquestadora de brechas (session_017i5ct7uoYJBLounR2rYA4U), con toda la tanda adentro. #972 queda abierto sin cambios hasta que ese pase llegue a main y se cierre como superado |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El merge publica la landing | publicación pública no revisada | merge solo con confirmación explícita |
| Algún entorno de producción despliega desde main | despliegue no previsto | se pregunta al usuario antes del merge |
| CI del PR rojo por infraestructura | no se puede afirmar verde | causa por check, sin maquillar |
