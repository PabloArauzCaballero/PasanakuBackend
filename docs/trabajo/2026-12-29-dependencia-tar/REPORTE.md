# Reporte — `tar` 8.1.6

> **AVANCE: 2 / 3 — 66,7 %.** Falta la CI.

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dep-tar-20261229`
- Peldaño: escrito (2); el resto lo da la CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `tar` pasa de 8.0.2 a 8.1.6, la mínima que corrige los cinco avisos | `yarn install --mode=update-lockfile` | solo cambia esa entrada |
| H1.S1.M2 | 8.1.6 no tiene avisos | `POST api.osv.dev/v1/query` | lista vacía |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | la corrida del PR |

## Evidencia
```text
8.0.2: ['GHSA-2h56-6pjq-xv8m', 'GHSA-5vw7-xqq4-x9hg', 'GHSA-9pfw-68pj-348w', 'GHSA-hjrx-998g-jwmr', 'GHSA-q6pp-gp3x-fc7h']
8.1.6: []
```
El mismo control pasó a las 18:15 UTC en el PR #1213 y falló en `dev` unas dos horas después, sin que cambiara el lockfile: los avisos son nuevos.

## No cubierto
La instalación completa y los usos de `tar` a través de `node-gyp` los ejercita la CI.

## Desvíos del plan
ninguno

## Riesgos residuales
`node-gyp` declara `tar ^7.5.4` y se le fuerza una 8, igual que antes de este cambio.

## Decisiones y ambigüedades
ninguna
