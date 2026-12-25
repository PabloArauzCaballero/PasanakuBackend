# Plan — El rechazo por límite dice cuánto se puede todavía

- Fecha: 2026-12-25 · `nucleo-financiero` · Predecesor: corrida 5 (#1169) · Origen: E2 (TEST); E18, dueña de los límites, lo cedió
- Resultado observable: quien supera un tope ve en la app el importe que todavía puede mover.
- Kill-test: el rechazo AP-CU40-02 no trae el importe como dato.

## Hallazgos (leídos en el código)
- El importe está solo en el texto («queda 1000.00»). La app no lee importes de un texto.
- Ese mismo texto va a la bitácora (`ManejadorGlobalDeErrores`) y al evento `limite_rechazo`: hoy el importe de una persona queda en los registros (regla 90.2.1).
- La app ya entiende `detalle: {"disponible", "moneda"}`.
- Ese filtro de idempotencia (`aportaya.idempotencia.persistida`) está apagado en `nucleo-financiero`: la clave la busca cada operación antes de mirar la evidencia. No había una prueba de un retiro repetido con otra evidencia (R2).

## Diseño
1. El menor disponible entre las ventanas que frenan. Nunca menos de `0.00`.
2. Solo en AP-CU40-02: en AP-CU40-01 no hay tope configurado, y AP-CU40-03 es por cantidad.
3. No cambia ningún campo del contrato: `detalle` ya existe y es libre. Queda escrito en el contrato (3.38.0).
4. El importe sale del texto: va solo en la respuesta, a quien pidió, sobre su propio límite.

## Alcance
- IN: el detalle y las dos pruebas. OUT: la recarga (condición 92, de E18).
- Ambigüedades: ninguna.

## H1 — Se sabe cuánto
**CA:** Dado un tope con 1.000,00 disponibles, cuando se piden 1.000,01, entonces el rechazo trae `1000.00` y `BOB`. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — El dato
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El menor disponible | Con varias ventanas, el menor; agotado o pasado, 0.00; por cantidad o sin tope, no va | `*EvaluacionDeTope*` | TODO |
| H1.S1.M2 | Llega a quien pide | El 422 de un retiro lo trae por HTTP, y pedir ese importe entra | `*CU40CuantoQueda*` | TODO |
| H1.S1.M5 | Lo que pidió F1 | Decimal exacto con su moneda; nunca el límite de quien recibe; ni en la bitácora ni en el evento | `*CU40CuantoQueda*` | TODO |
| H1.S1.M3 | Retiro repetido con otra evidencia (R2) | Hecho o rechazado, la misma clave devuelve el mismo retiro y no gasta la evidencia nueva | `*CU11OtraEvidencia*` | TODO |
| H1.S1.M4 | Regresión | 0 fallas | `nucleo-financiero`, `testBarrido` | TODO |
