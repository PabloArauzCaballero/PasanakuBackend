# Plan — Cierre de los planes chicos de octubre (triage contra origin/dev)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (solo `docs/trabajo/`) · Predecesor: los 8 planes listados abajo
- Resultado observable: cada microtarea abierta de los 8 planes queda HECHO (DoD ejecutado, salida en `evidencia/` de su plan), DESCARTADO («superada; confirmar con Pablo») o BLOQUEADO por decisión de negocio.
- Kill-test: un plan con microtareas `TODO`/`A MEDIAS` cuyo código ya existe en dev, sin triage.

## Alcance
- IN: `docs/trabajo/<8 planes>/{PLAN,REPORTE}.md` y su `evidencia/`.
- OUT: código de producto (no hizo falta: todo lo faltante estaba hecho por trabajos posteriores o es acción de servidor), despliegues, merges.
- Ambigüedades: cada DESCARTADO «superada» se confirma con Pablo.

## H1 — Triage de los 8 planes
**CA:** Dado cada plan, cuando se corre `python3 .claude/hooks/plan_status.py --root .`, entonces no queda `TODO` ni `A MEDIAS` salvo lo declarado en el REPORTE.
**DoD:** `plan_status.py` + salidas en cada `evidencia/triage-20261208-*.txt`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ejecutar-reportes (4) | 4/4 HECHO | webTest auditoria 82/82 · ng test 1679/1679 | HECHO |
| H1.S1.M2 | arreglos-ci-y-backoffice (4) | 10/10 HECHO | `gh api pulls/98,99,103` merged | HECHO |
| H1.S1.M3 | resolver-conflictos-prs-60-63 (9) | sin TODO | goldens 322/322 · PR #60/#63 merged | HECHO |
| H1.S1.M4 | codigo-acceso-por-correo (4) | sin TODO | `gh api pulls/85,91,102` merged | HECHO |
| H1.S1.M5 | traspaso-por-subasta (5) | sin abiertas | subasta retirada (410, EJEC11) | HECHO |
| H1.S1.M6 | arenas-e-inicio-75 (12) | sin TODO | aportes CU21 16/16 · flutter 26/26 | HECHO |
| H1.S1.M7 | recorrido-real-local (5) | solo A MEDIAS declarado | identidad 3/3 | HECHO |
| H1.S1.M8 | tableros-por-rol (9) | sin TODO/A MEDIAS | nucleo CU14 contra-asiento · Collector real | HECHO |
