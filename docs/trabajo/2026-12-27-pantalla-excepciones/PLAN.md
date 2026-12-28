# Plan — Pantalla de excepciones de segregación (e13 H1.S2.M5)
- Fecha: 2026-12-27 · Repo: PasanakuBackend · Solo apps/backoffice
- Resultado observable: quien asigna ve el conflicto y pide la excepción; otra persona la aprueba o rechaza.
- IN: pantalla, pedido en el cuadro de asignar rol, menú y ruta. OUT: identidad, semilla, tareas-que-no-cierran.txt.
## H1 — Excepción temporal desde el backoffice
**CA:** Dado un rol que completa un par, cuando se elige, entonces se ve el conflicto, se pide la excepción y otra persona la resuelve. **DoD:** specs, typecheck, lint. **Estado:** A MEDIAS (sin prueba visual)
### H1.S1 — Pantalla
**CA:** igual al hito. **DoD:** `corepack yarn test:front`. **Estado:** A MEDIAS (sin prueba visual)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Conflicto y pedido en el cuadro de asignar | se ve antes de enviar | spec de la pantalla | HECHO |
| H1.S1.M2 | Lista, aprobar y rechazar | cuatro estados | spec de la pantalla | HECHO |
| H1.S1.M3 | Tareas por rol | sin líneas nuevas | `tareas-por-rol.spec.ts` | HECHO |
