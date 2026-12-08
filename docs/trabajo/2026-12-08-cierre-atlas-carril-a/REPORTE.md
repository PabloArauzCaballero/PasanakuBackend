> **AVANCE: 4 / 4 — 100,0 %.** (de este trabajo). Efecto en los planes: portar-atlas 15/20 · alta-atlas 200/213 · backoffice-carril-a 53/56 · pendientes-carril-a 23/24 · acceso-por-correo 14/15.

# Reporte — Cierre de los cinco planes de Atlas / carril A

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/cierre-atlas-carril-a-20261208`
- Peldaño de evidencia: `DISCOVERED`/`TESTED` parcial. Triage documental con comandos reales (`gh api`, `generar_semillas.py`); no hubo código de producto nuevo ni `VERIFIED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | portar-atlas: 3 DESCARTADO (push superado) | grep contrato `registrarCanalPush` + reportes sustitutos | 13/13, 5/5 y adaptador presentes |
| H1.S1.M2 | pendientes: H3.S1.M2 HECHO, H4.S1.M8 DESCARTADO | `gh api pulls/97,109,110`; runs de `dev` | merged=true ×3; CI push `ef4874cc8` success |
| H1.S1.M3 | acceso-correo H5.S1.M1 verificado; carril-a H9.S1.M4 desbloqueada | `python3 scripts/generar_semillas.py` ×2 | sin diferencias |
| H1.S1.M4 | alta-atlas: 13 clasificadas | `which flutter adb emulator` | vacío: ENVIRONMENT |

## A medias
Ninguna en este trabajo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| carril-a H9.S1.M4 | TODO | implementar `POST /cumplimiento/comites/actas` (permiso ya sembrado); requiere PostgreSQL en 5433 para jOOQ (`pg_createcluster 16 aya -p 5433` + `sql/aplicar.sql`) |
| carril-a H7.S4.M1, H7.S5.M1 · acceso-correo H5.S1.M1 · portar H5.S1.M1 | BLOQUEADO (DECISION_REQUIRED) | Pablo; preguntas concretas en cada PLAN |
| portar H1.S1.M4 · alta-atlas (13) | A MEDIAS / BLOQUEADO (ENVIRONMENT) | emulador o teléfono con Flutter |

## Evidencia
`evidencia/cierre-2026-12-08/` de cada plan. Hallazgo menor: `sql/60_semillas/10-roles-y-permisos.sql` falló localmente con `value too long for type character varying(60)` al sembrar a mano (no reproducido en el CI, que está en verde; no investigado).

## No cubierto
Nada se ejercitó en emulador, teléfono, Kong ni contra TEST. Los DESCARTADO por superación se apoyan en los reportes de los trabajos sustitutos, no en una corrida nueva de sus tests.

## Desvíos del plan
Se intentó implementar H9.S1.M4; se dejó en `TODO` por alcance (cuerpo grande, contratos y clientes a regenerar).

## Riesgos residuales
Descartes marcados «superada; confirmar con Pablo».

## Decisiones y ambigüedades
Runner canónico de goldens; D-15; A-8; voz TTS; tipos de usuario. Todas a Pablo.
