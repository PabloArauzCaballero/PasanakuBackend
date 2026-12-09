# Plan — Cierre de los planes tanda2 (L1, L2, L3L5, L4L6)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (solo `docs/trabajo/`) · Predecesor: [tanda2-l1](../2026-11-21-tanda2-l1/PLAN.md), [l2](../2026-11-21-tanda2-l2/PLAN.md), [l3l5](../2026-11-21-tanda2-l3l5/PLAN.md), [l4l6](../2026-11-21-tanda2-l4l6/PLAN.md)
- Resultado observable: cada microtarea abierta de los cuatro planes queda HECHO con su DoD re-ejecutado y la salida en `evidencia/`, DESCARTADO por superada, BLOQUEADO solo por una DECISION_REQUIRED con su pregunta, o igual que antes con el triage anotado.
- Kill-test: una microtarea marcada HECHO cuyo comando de su fila no pasa hoy sobre `origin/dev`.

## Alcance
- IN: filas y evidencia de los cuatro PLAN/REPORTE; código solo si una microtarea lo exige.
- OUT: todo lo que no sea esa carpeta; no se tocó código de producto en esta sesión.
- Ambigüedades registradas: ver REPORTE.

## H1 — Cierre de planes
**CA:** Dado cada plan, cuando se lee su tabla, entonces cada estado coincide con lo que `origin/dev` hace hoy.
**DoD:** `python3 .claude/hooks/plan_status.py --root .` coherente con los REPORTE de cada plan.
**Estado:** A MEDIAS

### H1.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entorno de verificación: PostgreSQL 16 en 5433 con `sql/aplicar.sql` y `dockerd` para Testcontainers | `./gradlew :servicios:aportes:integrationTest --tests '*CU21P16AperturaRepetidaTest'` corre | ese comando → BUILD SUCCESSFUL, 6 tests 0 fallas (`../2026-11-21-tanda2-l1/evidencia/H2.S1.M5-cuotas-al-abrir-periodo.txt`) | HECHO |
| H1.S1.M2 | Cerrar lo cerrable de L1 | 14/20 | `plan_status.py` · actualizado por impl4 2026-12-08: 14/20 y una fila DESCARTADO por D17; lo que sigue abierto tiene triage en el plan de L1 (2026-12-08-impl4-tanda2/REPORTE.md) | A MEDIAS |
| H1.S1.M3 | Cerrar lo cerrable de L2 | 16/22 | `plan_status.py` · actualizado por impl4 2026-12-08: 17/22 (H1.S3.M6 cerrada por D13 citando #790); el resto con triage en el plan de L2 | A MEDIAS |
| H1.S1.M4 | Cerrar lo cerrable de L3L5 | 14/29 | `plan_status.py` · actualizado por impl4 2026-12-08: 15/30 (H1.S1.M6 cerrada; fila nueva H1.S1.M8); el resto con triage en el plan de L3L5 | A MEDIAS |
| H1.S1.M5 | Cerrar lo cerrable de L4L6 | 18/30 | `plan_status.py` · actualizado por impl4 2026-12-08: 21/30 (H1.S3.M5 cerrada); el resto con triage en el plan de L4L6 | A MEDIAS |
