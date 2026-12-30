# Plan — Lote `roles` del cien por ciento

- Fecha: 2026-12-30 · Rama: `claude/cien-roles-20261230` (desde `origin/dev`) · Contrato: `GUIA.md` de la rama `claude/cien-guia-20261230`
- Resultado observable: cada fila de los seis planes del lote queda `HECHO` con su prueba, o dice qué falta y quién lo hace.
- Kill-test: una fila marcada `HECHO` sin comando corrido.

## Alcance
- IN: planes `2026-12-25-e13-roles-segregacion`, `2026-12-27-cierre-roles`, `2026-12-25-e17-acceso-personas`, `2026-12-27-cierre-e17`,
  `2026-12-25-e12-autenticador`, `2026-12-25-e13-aviso-superusuarios`, y los extras pedidos.
- OUT: código de `erp` nuevo, `garantia`, `aportes` y `tarifas`; TEST y servidores; PR; `dev`, `test` y `main`.

## H1 — El lote cerrado o explicado
**CA:** ninguna fila del lote queda sin estado real. **DoD:** `plan_status.py` y el reporte. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Extras pedidos (huella de lo aprobado, lectura general, correo verificado, freno de ingreso y tope por origen, destrabe con código, accesos sin uso, ficha entre dos) | Cada uno con prueba | suites de los servicios tocados | HECHO |
| H1.S1.M2 | Filas pendientes de los seis planes | Cerradas con prueba | `plan_status.py` | A MEDIAS: 159 de 164; ver REPORTE |

El detalle de cada fila vive en su plan; acá no se duplica.
