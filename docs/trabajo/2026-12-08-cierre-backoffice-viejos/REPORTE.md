# Reporte — Cierre de los tres planes viejos del backoffice

> **AVANCE: 4 / 4 — 100,0 %.** (de este trabajo). Efecto en los planes: 2026-10-26 10/10 · 2026-10-18 56/61 (91,8 %) · 2026-10-24 22/32 (68,8 %).

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cierre-backoffice-viejos-20261208`
- Peldaño de evidencia: `TESTED` en frontend del backoffice (unitarias y a11y contra `origin/dev`); sin `VERIFIED` (no se ejercitó e2e ni TEST con sesión real).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Plan 2026-10-26 sin filas TODO | `npx ng test --watch=false --include='src/app/nucleo/menu*.spec.ts' …` | 5 archivos / 130 PASS |
| H1.S1.M2 | Plan 2026-10-18 triado | `yarn typecheck` · `yarn lint` · `yarn test:front` · `yarn test:a11y` | 0 · OK · 228/1679 PASS · 51/111 PASS |
| H1.S1.M3 | Plan 2026-10-24 triado | `curl …/api/v1/sesiones` · `gh api …/pulls/187` | 401 · merged=true |
| H1.S1.M4 | Regla 95.2 en el lint | `python3 -I scripts/test_verificar_estados_frontend.py` | 4 tests OK; mutación: FALLA con pantalla muda, OK sin ella |

## A medias
Ninguna en este trabajo. Las que quedan abiertas en los planes viejos están en sus `REPORTE.md` (sección «Cierre 2026-12-08»): H3.S3.M1 (textos de vacío) y H4.B.M1 (DoD de integración).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Plan 24 H1.S1.M2–M4, H6.S1.M3 · Plan 18 H7.S1.M3 | BLOQUEADO | credencial y segundo factor del operador de TEST (Pablo) |
| Plan 24 H4.B.M3, H4.B.M4 | BLOQUEADO (ENVIRONMENT) | PostgreSQL local para compilar `servicios/*` |
| Plan 24 H4.B.M5 | BLOQUEADO (DECISION_REQUIRED) | Pablo: ¿`/extraccion/*` se mapea a `auditoria` (recomendado) o se crea el servicio? |
| Plan 24 H3.S3.M1 | A MEDIAS | redactar ~52 textos de vacío con porqué y acción |

## Evidencia
Ver `evidencia/cierre-2026-12-08/` en cada plan. Entorno: `corepack enable`, `yarn install --immutable`, `yarn workspace @aportaya/tokens build`, `./gradlew generateOpenApiClients`, `yarn workspace @aportaya/simulado build` (artefactos ignorados por git; sin ellos los specs no compilan: ENVIRONMENT, no producto).

## No cubierto
e2e Playwright; mediciones de latencia; suites de `servicios/*`; verificación contra TEST con sesión real; suite de `packages/ui` y e2e no se corrieron.

## Desvíos del plan
Se reescribieron 10 celdas «lint TODO OK» → «lint OK» en el plan 2026-10-18 (el parser las leía como TODO).

## Riesgos residuales
Seis filas DESCARTADO por «superada» dependen de la confirmación de Pablo.

## Decisiones y ambigüedades
- No se levantó PostgreSQL local ni servidores (instrucción de la sesión): por eso no hay pruebas de `servicios/*`.
- `git checkout -- gradlew.bat` en el clon principal fue denegado; se trabajó en un worktree (`/home/user/wt`) sin tocar esa modificación local previa.
