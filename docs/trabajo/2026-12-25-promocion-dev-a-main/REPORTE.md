# Reporte — Promover dev a main

> **AVANCE: 2 / 4 — 50,0 %.** El PR #972 (árbol idéntico a dev) está abierto y su CI corre. Todavía no se mergeó: el merge a main publica la landing y saltea test, y lo confirma el usuario.

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `claude/promocion-dev-a-main-20261225` (PR #972 → main), `claude/promocion-plan-20261225` (este plan → dev)
- Peldaño de evidencia: `WRITTEN` para la promoción (commit en GitHub con el árbol comprobado contra dev). Sin CI leído todavía.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Rama desde main con merge de dev; árbol = dev; sin reescribir historial | `git diff --quiet origin/dev HEAD` · `git merge-base --is-ancestor origin/main HEAD` | PASS: 0 y 0 · `evidencia/H1.S1-rama-y-pr.txt` |
| H1.S1.M2 | PR de promoción abierto | `gh api pulls/972` | PASS: #972 open, base=main, head=dceb31b4 |

## A medias
### H1.S1.M3 — CI de #972
- Qué anda: el PR existe y GitHub lanzó su CI.
- Qué no anda: todavía no hay resultado.
- Qué falta exactamente: leer los check-runs de dceb31b4, pegarlos en `evidencia/` y nombrar la causa de cada rojo.
- Dónde quedó: rama `claude/promocion-dev-a-main-20261225`, commit dceb31b4.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO — DECISION_REQUIRED | Que el usuario confirme el merge de #972 sabiendo que publica la landing (`pages-landing.yml`) y que saltea test |

## Evidencia
```text
$ git log -1 --format="%h parents=%p"
dceb31b48 parents=38e5fe977 a1839f59f
$ git diff --quiet origin/dev HEAD; echo $?
0
$ git log --no-merges --format="%an" origin/dev..origin/main | sort | uniq -c
     20 dependabot[bot]
```
- Artifact de capturas: ninguno (sin cambio visual propio).

## No cubierto
- No se ejecutó nada localmente: el árbol es el de dev, ya verificado en el CI de #960. Lo que corre ahora es el CI del PR sobre ese árbol.
- No se sabe si algún entorno fuera del repo (Coolify) despliega desde main. Hay que preguntarlo antes del merge.

## Desvíos del plan
- El plan va a dev en una rama aparte (`claude/promocion-plan-20261225`) para que el árbol de #972 sea exactamente el de dev.

## Riesgos residuales
- Los 20 bumps de dependabot que solo estaban en main se descartan; dependabot los va a volver a proponer contra la main nueva.
- test queda detrás de main mientras #940 y #961 sigan abiertos.

## Decisiones y ambigüedades
- Se saltea test por pedido explícito del usuario («Promover dev a main»). A confirmar al mergear.
