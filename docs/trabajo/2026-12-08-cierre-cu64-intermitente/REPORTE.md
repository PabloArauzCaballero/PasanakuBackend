> **AVANCE: 5 / 5 — 100,0 %.**

# Reporte — Cierre del intermitente CU-64 `mismoAcuerdoEnParalelo`

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/cierre-cu64-intermitente-20261208 (desde origin/dev efe586a58)
- Peldaño de evidencia alcanzado: `TESTED` (integración real contra PostgreSQL 16 en Testcontainers; sin servicio HTTP levantado). Sin cambio de código de producto: el peldaño es el de la verificación de lo ya presente en dev.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El arreglo ya está en dev (2026-12-07) y la causa citada con ruta:línea | `evidencia/descubrimiento.txt` | PASS |
| H1.S1.M2 | Rojo de control: con el early-return idempotente desactivado (orden viejo, temporal), el reintento recibe `Solo quien tiene el cupo puede traspasarlo` (AP-CU64-06) | `:servicios:grupos:integrationTest --tests *CU64TitularYAcuerdoTest --rerun-tasks` | 111 tests, 1 fallo esperado, `evidencia/rojo-control.txt` |
| H1.S1.M3 | 100 corridas seguidas de `mismoAcuerdoEnParalelo` sobre dev sin cambios de producto | idem con `@RepeatedTest(100)` temporal | 100 tests, 0 fallos, `evidencia/bucle-verde.txt` |
| H1.S1.M4 | `:servicios:grupos:test`, `spotlessCheck` e `integrationTest --rerun-tasks` completos | ver evidencia | rc=0; integrationTest 373/0, `evidencia/grupos-test-spotless-integrationTest.txt` |
| H1.S1.M5 | Filas de H3.S3.M6 (mvp-ciclo-central) y de este plan actualizadas | `git diff` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna. (H2.S1.M1 de 2026-12-07, CU-11, no es de esta tarea y sigue A MEDIAS.)

## Evidencia
Índice en `evidencia/`: `descubrimiento.txt`, `rojo-control.txt`, `bucle-verde.txt`, `grupos-test-spotless-integrationTest.txt`.

## No cubierto
- La carrera real no reproduce el rojo ni con el orden viejo (100/100 verdes con el código viejo no medido; el rojo es el test secuencial `reintento…`); la causa se demuestra por el caso determinista, no por la carrera.
- No se corrió contra el servicio levantado por HTTP ni en CI.
- No se midió el "gate de líneas": el repo no define uno aparte de spotless/cobertura; se corrió `spotlessCheck`. Los cambios son solo documentación.

## Desvíos del plan
- El encargo suponía que el arreglo faltaba; ya estaba en dev (2026-12-07). Se cerró con evidencia nueva y sin código de producto.
- El entorno no tenía Docker ni Postgres 5433: se levantó `dockerd` local, la imagen `postgres:16` desde `mirror.gcr.io` (Docker Hub dio 429) y un contenedor descartable en 5433 para `generateJooq`. `TESTCONTAINERS_RYUK_DISABLED=true`. Todo se baja al cerrar.

## Riesgos residuales
- Un intermitente por otra vía distinta de la demostrada no se descarta con 100 corridas en una máquina.

## Decisiones y ambigüedades
- Se mantiene el contrato estricto (mismo traspaso o AP-CU64-05, nunca 06) sobre el relajado de a7b984244. Confirmar con grupos (CU-64).
