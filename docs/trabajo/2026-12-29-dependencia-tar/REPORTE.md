# Reporte — `tar` 8.1.6 y `node-gyp` 13.2.0

> **AVANCE: 4 / 4 — 100,0 %.** En `dev` desde `2a7de421b` (#1230).

- Fecha: 2026-12-29 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dep-tar-20261229`
- Peldaño: escrito (2) en el repo; la descarga de cabeceras, observada fuera de él.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `tar` pasa de 8.0.2 a 8.1.6, la mínima sin avisos | `yarn install --mode=update-lockfile` | solo cambian `tar` y `node-gyp` |
| H1.S1.M2 | 8.1.6 no tiene avisos | `POST api.osv.dev/v1/query` | lista vacía |
| H1.S1.M2a | `node-gyp` 13.2.0 descarga las cabeceras de Node | `node-gyp install --devdir=<carpeta>` | 13.0.1: `extract needs input or file`, 0 cabeceras; 13.2.0: `ok` |
| H1.S1.M3 | La CI pasa | corridas 52610524826 y 52610524517 sobre `dev` | en verde; el job de iOS se relanzó una vez porque GitHub no asignó una Mac |

## A medias
ninguna

## Pendiente
ninguno

## Evidencia
```text
8.0.2: ['GHSA-2h56-6pjq-xv8m', 'GHSA-5vw7-xqq4-x9hg', 'GHSA-9pfw-68pj-348w', 'GHSA-hjrx-998g-jwmr', 'GHSA-q6pp-gp3x-fc7h']
8.1.6: []
```
El mismo control pasó a las 18:15 UTC en el PR #1213 y falló en `dev` unas dos horas después, sin que cambiara el lockfile: los avisos son nuevos.

## No cubierto
La instalación completa la ejercita la CI. La CI no demuestra la compilación de un módulo nativo, y no se revisó si algún
paquete la necesita. La descarga de cabeceras se probó en una carpeta aparte con las mismas versiones, en Node 22 de Mac.

## Desvíos del plan
Se sumó `node-gyp`: la 13.0.1 usa una forma de `tar` que la 8 quitó, y estaba rota desde que se forzó la 8.0.2 (`7656b41d2`).

## Riesgos residuales
Las notas de `tar` 8.2 nombran tres correcciones que OSV todavía no publica. Si las publica contra 8.1.6, el control vuelve a rojo.

## Decisiones y ambigüedades
Se toma 8.1.6 (veinte días publicada) y no 8.2.3 (un día).
