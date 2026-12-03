> **AVANCE: 3 / 8 — 37,5 %.** Implementación y dirigidos en verde (P16 11/11, CU21CuotaDelPeriodo 5/5). Falta regresión, ci_pasos, merge-tree. Commit WIP.

# Reporte — EJEC19 · P-16: abrir el periodo N con cuotas del N-1 impagas

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec19-p16-periodo-con-impagas` (desde nice-mayer `85c3d8e1f`)
- Peldaño: `servicios/aportes` WRITTEN (en curso).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 | Apertura de N pasa a `EN_MORA` las cuotas anteriores vencidas e impagas (precondición en el UPDATE), con bitácora y `aportes.cuota_en_mora` | `./gradlew :servicios:aportes:integrationTest --tests '*P16*' --tests '*CU21CuotaDelPeriodo*'` | PASS — `evidencia/dirigidos-1.txt` |
| H1.S3.M1 | 11 casos: todos al día, una impaga, todas impagas, parcial, gracia que vence hoy, reintento, reapertura con otro id, dos aperturas concurrentes, otro grupo, apertura inválida, grupo CONFORMADO | ídem | PASS 11/11, 0 fallos — `evidencia/dirigidos-1.txt` |
| H1.S1.M1 | Descubierto con test: HOY la apertura del periodo 2 procede y la cuota vencida e impaga del 1 queda `PENDIENTE` | `./gradlew :servicios:aportes:integrationTest --tests '*P16*'` | FAIL esperado: `expected: "EN_MORA" but was: "PENDIENTE"` — `evidencia/m1-rojo.txt` |

## A medias
ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S4.M1 … H1.S4.M5 | TODO | — |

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
