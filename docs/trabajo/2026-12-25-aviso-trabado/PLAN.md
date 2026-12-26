# Plan — Que un aviso de aporte no quede trabado

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h12` · Predecesor: ninguno
- Resultado observable: un aporte que no se pudo aplicar no deja un aviso «acreditado» preparado para siempre.
- Kill-test: `aporte_no_aplicado` antes que `aporte_cobrado` (son temas distintos, sin orden) deja el aviso en `CREADA`.

## Alcance
- IN: `AvisosDelCiclo` y sus pruebas. OUT: los avisos que ya hubieran quedado así (no salen ni se ven) y el aviso de «no se pudo aplicar», que no existe.

## H1 — El orden no importa
**CA:** Dado un pago que no se aplicó, cuando el cobro llega después o al mismo tiempo, entonces no queda ningún aviso preparado. **DoD:** pruebas con base real. **Estado:** HECHO

SIMULACION-65: no hay bloqueo. aceptado (en orden) | limite (al revés y a la vez) | invalido (repetido).

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Al revés no prepara nada | Cero avisos en `CREADA` | `CU80AvisosDelCicloTest` | HECHO |
| H1.S1.M2 | A la vez tampoco | El segundo espera al primero | `CU80AvisosDelCicloTest`, cruce determinista | HECHO |
| H1.S1.M3 | Suite, guardias, reporte y PR | En verde | suite | HECHO |
