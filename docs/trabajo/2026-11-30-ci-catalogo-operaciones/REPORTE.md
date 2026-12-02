> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Paso de CI contra el desfase del catálogo de operaciones

- Fecha: 2026-11-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/ci-catalogo-operaciones` (desde `origin/dev`)
- Peldaño de evidencia alcanzado (regla 30): **TESTED** — el bloque `run` del paso, extraído del YAML, se ejecutó en local en un entorno limpio con solo PyYAML; falta que lo ejecute la CI de verdad.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.M1 | Paso «Catálogo de operaciones generado desde OpenAPI sin divergencia» en el job `contratos`, con `::error` que dice qué comando correr y qué 3 archivos commitear | ejecución local del bloque `run` | exit 0 al día; exit 1 con el mensaje cuando hay desfase |
| H1.M2 | `contracts` ampliado con el generador y los 3 archivos generados, para que el job corra si solo cambian ellos | `python3 scripts/auditoria/detectar_cambios.py --base origin/dev --head HEAD` con un cambio en el generador | `contracts=true` |
| H1.M3 | Kill-test | [evidencia/kill-test.txt](./evidencia/kill-test.txt) | OpenAPI alterado sin regenerar ⇒ falla; restaurado ⇒ pasa |

## A medias
### H1.M4 — Push, PR contra `dev`, CI verde, aviso
- Qué anda: cambios escritos y probados en local.
- Qué falta exactamente: un push, PR fuera de borrador, CI verde (el paso nuevo corre en el job `contratos`) y aviso a `@parent`.
- Dónde quedó: rama local.

## Pendiente
Ninguno propio.

## Evidencia
[evidencia/kill-test.txt](./evidencia/kill-test.txt).

## No cubierto
- Ejecución del paso en el runner de GitHub (Python 3.12): en local se usó Python 3.13 con PyYAML recién instalado.
- Un cambio solo en `docs/entidades` (que `scripts/modelo.py` lee para las «tablas impactadas») no dispara el job: ampliarlo alargaría la CI en todo cambio de entidades. El desfase aparecería en el siguiente PR que toque un OpenAPI.
- La ampliación de `contracts` también activa `backend` y `frontend` (mismo efecto que cualquier cambio de contratos); no se midió el costo.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Un PR que cambie un OpenAPI ahora tiene que commitear también los catálogos regenerados (por diseño; el mensaje lo explica).

## Decisiones y ambigüedades
- Decisión de Pablo (relay 2026-11-30): sí al paso. Se verifican los tres archivos que escribe el generador, incluido `flujos.json`.

## Conciliación 2026-12-01 (orquestadora, sesión session_01979NUjuGtxGjtpR6w8PLXu)

Los IDs del PLAN.md pasaron de `H<n>.M<n>` a `H<n>.S1.M<n>` (y `H3.M8.<n>` a `H3.S8.M<n>`) para que `plan_status.py` los cuente (regla 20: tres capas). Mismo contenido, mismo orden.

H1.M4 → HECHO: #557 mergeado 2026-11-30 con CI de `868410eb0` ([run 46492790694](https://github.com/PabloArauzCaballero/PasanakuBackend/actions/runs/46492790694)) verde.
