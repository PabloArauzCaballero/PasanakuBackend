# Reporte — REV-12 3.ª pasada

> **AVANCE: 5 / 5 — 100 %.** Veredicto de la revisión: **FAIL (0 Alta · 1 Media · 3 Baja)**, ver [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev12-notificaciones` (solo `docs/`)
- Peldaño: revisión con ejecución real (regresión, ci_pasos, prueba temporal con rol real) — no aplica a producto.

## Completado
| ID | Qué | Comando | Resultado |
|---|---|---|---|
| M1 | Doble vs productor campo a campo | `git show`/`git diff --stat 634e18ac0 28b13bad9` | PASS → evidencia/s1 |
| M2 | Regresión `--rerun-tasks` | `./gradlew {comun-mensajeria,notificaciones}:{...}` | 1 rojo (R12-18) → evidencia/s2, s3 |
| M3 | `ci_pasos.sh` | `COLA=3 bash ci_pasos.sh` | «FALLOS: ninguno» → evidencia/s5 |
| M4 | R12-15 con rol real | prueba temporal, borrada | 5/5 con contexto de sistema → evidencia/s4 |
| M5 | INFORME | — | escrito |

## A medias
ninguna

## Pendiente
ninguna (las correcciones son de EJEC-12)

## No cubierto
Ver INFORME §No cubierto.

## Desvíos del plan
- La primera regresión falló por `generateJooq` (sin base en 5433, ENVIRONMENT): se levantó PostgreSQL efímera como la CI.

## Riesgos residuales
R12-20 (traba por oyente si falta una DLT), mitigado por `crear-topicos.sh`.

## Decisiones y ambigüedades
ninguna nueva
