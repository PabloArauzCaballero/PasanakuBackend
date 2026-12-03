> **AVANCE: 1 / 8 — 12,5 %.** H1.S1.M1 HECHO (rojo de descubrimiento). Implementación en curso. Commit WIP.

# Reporte — EJEC19 · P-16: abrir el periodo N con cuotas del N-1 impagas

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec19-p16-periodo-con-impagas` (desde nice-mayer `85c3d8e1f`)
- Peldaño: `servicios/aportes` WRITTEN (en curso).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Descubierto con test: HOY la apertura del periodo 2 procede y la cuota vencida e impaga del 1 queda `PENDIENTE` | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` | FAIL esperado: `expected: "EN_MORA" but was: "PENDIENTE"` — `evidencia/m1-rojo.txt` |

## A medias
ninguna (en curso H1.S2.M1).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M1 … H1.S4.M5 | TODO | — |

## Evidencia
- `evidencia/m1-rojo.txt`, `evidencia/esquema-x2.txt` (sql/aplicar.sql exit 0 dos veces en la misma base; sin cambio de `sql/`).

## No cubierto
pendiente de completar.

## Desvíos del plan
- El test se llama `CU21P16PeriodoConImpagasTest`: el filtro de `integrationTest` solo incluye `CU*Test`.

## Riesgos residuales
ver PLAN.

## Decisiones y ambigüedades
ver PLAN (A1–A4).
