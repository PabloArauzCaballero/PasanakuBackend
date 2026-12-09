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
| H1.S1.M2 | Cerrar lo cerrable de L1 | 14/20 | `plan_status.py` · 2026-12-09 (`plan_status.py`): 15/20; abiertas H1.S1.M5, H1.S1.M13 (A MEDIAS) y H2.S1.M3 (TODO); el triage de cada una está en el plan de L1. M5 exige validar consumidores en TEST; M13 es esquema con datos vivos (respaldo + expandir/contraer); H2.S1.M3 es DECISION_REQUIRED de contabilidad (qué códigos reemplazan a 9.x) | A MEDIAS |
| H1.S1.M3 | Cerrar lo cerrable de L2 | 16/22 | `plan_status.py` · 2026-12-09: 22/27 (el plan creció a 27 filas); abiertas H1.S1.M2, H1.S2.M4, H1.S2.M7 (A MEDIAS) y H1.S2.M6, H1.S2.M8 (TODO); triage en el plan de L2 | A MEDIAS |
| H1.S1.M4 | Cerrar lo cerrable de L3L5 | 14/29 | `plan_status.py` · 2026-12-09: 17/30; abiertas 13 (H1.S1.M5/M7/M8, H1.S2.M1/M6/M7/M9/M10/M11, H2.S1.M1/M2, H3.S1.M3/M4); triage en el plan de L3L5 | A MEDIAS |
| H1.S1.M5 | Cerrar lo cerrable de L4L6 | 18/30 | `plan_status.py` · 2026-12-09: 21/30; abiertas 9 (H1.S3.M2/M8/M9, H1.S4.M4, H2.S1.M1-M4, H2.S1.M13); triage en el plan de L4L6 | A MEDIAS |
