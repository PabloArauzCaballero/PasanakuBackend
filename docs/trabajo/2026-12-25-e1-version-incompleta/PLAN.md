# Plan — Una versión incompleta del tarifario no entra en vigencia

- Fecha: 2026-12-25 · Servicio: `tarifas` · Predecesor: #1134 · Origen: P2 de R5 en #1134 (PRODUCCIÓN)
- Resultado observable: quien pone en vigencia una versión a la que le falta la tarifa de algo que hoy se cobra recibe un rechazo que la nombra.
- Kill-test: poner en vigencia una versión sin la tarifa de una operación que la actual tiene.

## Hallazgos
- Desde la condición 98 una operación sin tarifa se rechaza. `ponerVigente` no mira si la versión está completa.
- Una versión copia los precios al publicarse: si la semilla agrega una tarifa después, la que ya está en preaviso no la tiene.

## Diseño
Al poner en vigencia se compara con la versión que rige, que no siempre es la inmediata anterior, y es esa la que se cierra. Una más vieja que la que rige no entra (AP-CU34-07).
La nueva: no puede perder una operación. No hace falta otra lista de operaciones. Dejar de cobrar algo se carga como gratuito.

## Alcance
- IN: la comprobación, AP-CU34-08, contrato 6.2.0 (6.1.0 es la condición 155). OUT: el texto en el backoffice.
- Ambigüedades: ninguna.

## H1 — La versión incompleta se rechaza
**CA:** Dado una versión sin una tarifa que hoy existe, cuando se la pone en vigencia, entonces se rechaza y sigue rigiendo la de antes. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — La comprobación
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El rechazo | Incompleta: AP-CU34-08 y nada cambia; completa: entra | `*CU34Rechazos*` | HECHO |
| H1.S1.M3 | Con otra versión en el medio (P2 de R5) | Compara y cierra contra la que rige; una más vieja no entra; el mensaje dice cómo salir | `*CU34Rechazos*` | HECHO |
| H1.S1.M2 | Regresión | 0 fallas | `tarifas`, `testBarrido` | HECHO |
