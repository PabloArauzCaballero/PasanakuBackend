# Plan — Cierre de los tres planes viejos del backoffice

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: `2026-10-18-backoffice-como-atlas`, `2026-10-24-backoffice-correccion-y-atlas`, `2026-10-26-backoffice-listados-y-navegacion`
- Resultado observable: cada microtarea abierta de esos tres planes queda HECHO (con salida pegada), DESCARTADO (superada, con ruta) o BLOQUEADO con causa; el avance sale de `plan_status.py`.
- Kill-test: `python3 .claude/hooks/plan_status.py --path <plan>` sigue mostrando filas `TODO` que el código actual ya cumple.

## Alcance
- IN: `PLAN.md`/`REPORTE.md`/`evidencia/` de los tres planes; `scripts/verificar_estados_frontend.py` (+ test), su cableado en `scripts/verificar_frontend.py` y `.github/workflows/ci.yml`.
- OUT: `servicios/*` (el build exige PostgreSQL local), e2e, despliegues, cualquier servidor.
- Ambigüedades: las filas DESCARTADO por «superada» se confirman con Pablo.

## H1 — Triage y cierre
**CA:** Dado cada plan, cuando se corre `plan_status.py`, entonces ninguna microtarea queda `TODO` sin haberse triado contra `origin/dev`.
**DoD:** `plan_status.py --path` de los tres planes + evidencia en `evidencia/cierre-2026-12-08/` de cada plan.
**Estado:** HECHO

### H1.S1 — Cierres
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Plan 2026-10-26: filas H1.S1.M1–M4 | 4 filas HECHO con specs corridos | `ng test` menú/pestañas/precarga → 130 PASS | HECHO — `2026-10-26-…/evidencia/cierre-2026-12-08/H1-specs-shell.txt` |
| H1.S1.M2 | Plan 2026-10-18: H2.S1.M4/M5, H7.S1.M1/M2, H4.S1.M5 | cada fila con estado y evidencia | typecheck + lint + `test:front` + `test:a11y` | HECHO — `2026-10-18-…/evidencia/cierre-2026-12-08/` |
| H1.S1.M3 | Plan 2026-10-24: H0.S6.M2/M3, H1.S1.M1, H3.S1.M1/M2, H3.S2.M1, H6.S1.* | cada fila con estado y evidencia | `curl`, `gh api`, inventario | HECHO — `2026-10-24-…/evidencia/cierre-2026-12-08/` |
| H1.S1.M4 | Regla 95.2 automática (plan 2026-10-24 H3.S3.M2) | el lint falla ante una pantalla sin estados | test 4 casos + mutación rojo/verde | HECHO — `2026-10-24-…/evidencia/cierre-2026-12-08/H3-S3-M2-regla-95-2.txt` |
