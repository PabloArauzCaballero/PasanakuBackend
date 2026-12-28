# Plan — Los movimientos se leen sin identificadores internos

- Fecha: 2026-12-25 · `nucleo-financiero` · Predecesor: ninguno (sobre `dev`) · Origen: E8, mirando la app contra los servicios reales
- Resultado observable: en sus movimientos la persona lee «Entrega del pozo», no «Entrega del pozo» seguido de un código de 36 letras.
- Kill-test: un movimiento de una cuota trae un UUID en su texto.

## Hallazgos (leídos en el código)
- Los textos del aporte, el reembolso, la entrega y la cobertura guardan el identificador del pago, del reembolso o de la entrega.
- El libro no se edita (regla 91.1.3): cambiar lo que se escribe no arregla los movimientos que ya existen.

## Diseño
Se limpia al mostrar, en un solo lugar. El libro queda igual, con su identificador, y los viejos también se leen bien.

## Alcance
- IN: `consultarMovimientos` de la billetera. OUT: el libro, el libro de asientos y el extracto (E11).
- Ambigüedades: ninguna.

## H1 — Se entiende
**CA:** Dado un movimiento cuyo texto guarda un identificador, cuando la persona lo mira, entonces lee la frase sin él. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — El texto
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Sin identificador | Todos los textos que hoy se escriben quedan legibles; uno sin identificador no cambia | `*TextoDelMovimiento*`, `*Movimientos*Web*` | HECHO |
| H1.S1.M2 | Regresión | 0 fallas | `nucleo-financiero`, `testBarrido` | HECHO |

## Cierre 2026-12-27 (rama `claude/f1-cierre-ramas-20261227`)
TextoDelMovimiento (2) y las pruebas de movimientos (17) sin fallas; nucleo-financiero (2092) y testBarrido sin fallas.
