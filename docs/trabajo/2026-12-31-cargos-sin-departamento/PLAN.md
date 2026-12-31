# Plan — Cargos sembrados sin departamento

- Fecha: 2026-12-31 · Repos afectados: este · Predecesor: pase a TEST del 30/12
- Resultado observable: en TEST, quien administra la plataforma ve sus avisos en la campana del backoffice.
- Kill-test: `GET /notificaciones/avisos-internos` con la cuenta de operación devuelve `[]` habiendo avisos para su cargo.

## Alcance
- IN: la semilla de cargos completa `departamento` en los que ya existían; control de base existente que lo exige.
- OUT: `PerfilDeAcceso` y las políticas de fila (ya deciden bien con el dato completo); corregir TEST a mano.

## H1 — Los cargos de una base vieja quedan como los de una nueva
**CA:** Dado un cargo creado antes de `rol.departamento`, cuando se aplica la semilla, entonces queda con su departamento.
**DoD:** `scripts/ci/esquema_sobre_base_existente.sh` rojo sin el arreglo y verde con él; campana vista en TEST.
**Estado:** A MEDIAS

### H1.S1 — Semilla y control
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Causa | Se sabe por qué la campana sale vacía | lectura en TEST y semilla | HECHO |
| H1.S1.M2 | Control en rojo | Sin el arreglo, falla | `evidencia/rojo-y-verde.txt` | HECHO |
| H1.S1.M3 | Semilla corregida | Con el arreglo, pasa por los dos caminos y dos veces | `evidencia/rojo-y-verde.txt` | HECHO |
| H1.S1.M4 | Verlo en TEST | La campana muestra los avisos del cargo | pedido real tras el próximo pase | TODO |
