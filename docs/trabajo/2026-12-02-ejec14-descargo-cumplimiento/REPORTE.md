# Reporte — EJEC-14 · El descargo (CU-25) lo resuelve cumplimiento (P-12)

> **AVANCE: 2 / 7 — 28,6 %.**

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-ejec14-descargo-cumplimiento`
- Peldaño de evidencia alcanzado: semillas `VERIFIED` (base real descartable); backend `WRITTEN` (build pendiente: otras sesiones ocupan Gradle)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 | `INCUMPLIMIENTO_RESOLVER` pasa a OFICIAL_CUMPLIMIENTO y ANALISTA_CUMPLIMIENTO en el JSON fuente; DELETE re-ejecutable retira OPERATIONS_MANAGER y COLLECTIONS_MANAGER; SQL regenerado | `python3 scripts/generar_semillas.py` + `git diff --stat -- sql/ seeders/` | PASS — solo los dos archivos de roles (`evidencia/H1-S2-M1-diff-sql.txt`) |
| H1.S2.M2 | Esquema aplicado ×2 sin error; siembra ×2; base vieja simulada → la nueva siembra borra las 2 concesiones viejas y la 3ª corrida no toca nada; 0 huérfanos, 0 duplicados, ORGANIZADOR sin el permiso; `verificar_boveda.py` TODO OK | `psql -f sql/aplicar.sql` ×2, `sembrar.sql` ×2, `matriz.sql` | PASS (`evidencia/H1-S2-M2-semillas.txt`, `-esquema-x2.txt`, `-verificar_boveda.txt`) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M1, H1.S1.M2, H1.S3.M1, H1.S3.M2, H1.S4.M1 | TODO (código escrito y empujado; sin correr) | que termine el Gradle de otras sesiones (regla 70: un build a la vez) |

## Evidencia
ninguna todavía

## No cubierto
ninguna todavía

## Desvíos del plan
ninguno

## Riesgos residuales
ver PLAN.md

## Decisiones y ambigüedades
A1, A2, A3 en PLAN.md (a confirmar con Pablo).
