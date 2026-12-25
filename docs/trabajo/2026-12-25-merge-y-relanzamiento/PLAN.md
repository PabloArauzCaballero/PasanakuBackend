# Plan — Mergear lo pendiente y relanzar los planes recientes

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (GitHub), PasanakuFrontend (espejo, solo lectura) · Predecesor: 2026-12-13-cierre-backoffice, 2026-12-16-ci-verde-para-mergear
- Resultado observable: en GitHub no queda ningún PR a `dev` con trabajo sin integrar, y cada plan reciente (≥ 2026-12-09) con microtareas abiertas tiene una sesión asignada o una causa registrada (dispositivo / decisión de negocio).
- Kill-test: `gh api repos/.../pulls?state=open&base=dev` devuelve algo con diff ≠ 0, o una fila abierta de un plan ≥ 2026-12-09 no aparece en la tabla de reparto.

## Alcance
- IN: merge de PRs a `dev` con CI verde; cierre con comentario de PRs con diff 0; descubrimiento de ramas de diciembre sin integrar; reparto de planes recientes en sesiones con lotes disjuntos.
- OUT: planes anteriores al 2026-12-09 (se dejan cerrados por pedido del usuario); ramas viejas con PR cerrado a propósito (se conservan, no se tocan); merges a `test` y a `main` (requieren decisión: ver ambigüedades).
- Ambigüedades: (1) ¿mergear #940 y #961 a `test`? #940 exige respaldo restaurado de TEST antes; #961 es borrador hasta que #960 esté en dev. Supuesto: no se mergean sin confirmación del usuario. (2) Dependabot a `main` (#957, #963–#965) con 3 checks en rojo: no se mergean; su diagnóstico va a la sesión S1.

## H1 — Integrar y repartir
**CA:** Dado los PRs abiertos al 2026-12-25, cuando termina el turno, entonces ningún PR a `dev` con diff ≠ 0 queda abierto y cada plan reciente pendiente tiene dueño.
**DoD:** listado de PRs abiertos pegado en el REPORTE · tabla de reparto con id de sesión.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Mergear #960 (contiene #941–#956) | #960 merged | `gh api pulls/960` merged=true | HECHO |
| H1.S1.M2 | Mergear #894 (1 commit fuera de #960) | merged | `gh api pulls/894` | HECHO |
| H1.S1.M3 | Cerrar #860, #876, #879 (diff 0 contra dev) | cerrados con comentario | `gh api compare` files=0 | HECHO |
| H1.S1.M4 | Ramas de diciembre sin integrar inventariadas | lista en evidencia | `evidencia/ramas-sin-integrar.txt` | HECHO |
| H1.S2.M1 | Planes recientes clasificados | tabla en REPORTE | `plan_status.py --json` | HECHO |
| H1.S2.M2 | Sesiones lanzadas S1–S5 | id por sesión | `create_session` | HECHO |
