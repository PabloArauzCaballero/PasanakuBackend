> **AVANCE: séptima pasada 5 / 5 microtareas — 100 %. Veredicto FAIL (0 Alta · 1 Media R7-35 · 1 Baja R7-36)** sobre `2ee5ba7ff`: regresión 1223/1223, ci_pasos 15/15, esquema ×2 exit 0, pacto productor = consumidor (sha256 `c4b566ee…`). R7-35: falta declarar que EJEC-7 se integra junto o después de EJEC-11 (que pasó a tanda 2). Detalle en [INFORME.md](./INFORME.md).

# Reporte — REV-7 sexta pasada (EJEC-7b + 7c)

> **AVANCE: 6 / 6 — 100,0 %.** Veredicto de la revisión: **FAIL** (0 Alta, 1 Media R7-31, 3 Baja). Detalle y evidencia en [INFORME.md](./INFORME.md).

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-rev7-moneda`
- Peldaño de la revisión: `TESTED` (regresión 1625/1625, ci_pasos 15/15, esquema ×2; R7-31 reproducido en la frontera, sin E2E)

## Completado
Ver la tabla «Completado» del INFORME (R6.M1..M6, cada uno con su comando y su evidencia en `evidencia/`).

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
`evidencia/S6-esquema.txt`, `S6-regresion.txt`, `S6-ci-pasos.txt`, `S6-ataques-p27.txt`, `CU35Rev7SextaTest.java.txt`, `S6-R7-31-npe-grupos.txt`.

## No cubierto
Ver INFORME §No cubierto (E2E garantía↔grupos, suite de grupos, HTTP concurrente real, cumplimiento, clientes).

## Desvíos del plan
Regresión ampliada a garantía y organizador; verificación del consumidor grupos.

## Riesgos residuales
Docker Hub 429 en el entorno de nube (se usó mirror.gcr.io).

## Decisiones y ambigüedades
Severidad de R7-31 (Media) y R7-32 (Baja), razonadas en el INFORME.
