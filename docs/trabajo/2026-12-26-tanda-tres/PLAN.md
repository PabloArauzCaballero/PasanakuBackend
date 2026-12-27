# Plan — Tercera tanda hacia `dev`

- Fecha: 2026-12-26 · Repos afectados: PasanakuBackend · Predecesor: #1205
- Resultado observable: `dev` tiene, en una sola fusión, las piezas aprobadas para el pase a TEST del domingo.
- Kill-test: una punta aprobada que no sea antecesora de `dev` después de fusionar.

## Alcance
- IN: 307, #1147, 111, 65, 208, 245, 284, 181, 286, 120, 277, 218, 116, 216.
- OUT: 127 (si no se aprueba antes del cierre), la cuota con código, el pase a `test`.

## H1 — La tanda entra a `dev`
**CA:** Dado cada SHA aprobado, cuando se fusiona el PR, entonces es antecesor de `dev` y la CI de `dev` queda en verde.
**DoD:** `git merge-base --is-ancestor <sha> origin/dev` por cada SHA · CI del PR y de `dev`.
**Estado:** EN CURSO

### H1.S1 — Unión
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir los SHA aprobados | Sin conflictos | `git log --merges` | HECHO |
| H1.S1.M2 | Generados al día | Ningún archivo cambia | `bash scripts/regenerar.sh --rapido` | HECHO |
| H1.S1.M3 | Pruebas pedidas de 116 y 120 | Fallan con la mutación | SHA de negocios y su revisión | HECHO |
| H1.S1.M4 | CI del PR en verde | Agregado de ADR-044 en verde | CI del PR | HECHO: agregado en verde; en esa corrida el simulador de iOS estaba en rojo, y pasó en la de `dev` 52143406804 ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
| H1.S1.M5 | Fusionar y comprobar | Ascendencia y CI de `dev` | los dos comandos del DoD | HECHO ([salida](../2026-12-27-cierre-recorridos/evidencia/filas-viejas.txt)) |
