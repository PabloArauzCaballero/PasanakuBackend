# Plan — El corte de 20 segundos, probado en el pago de una cuota

- Fecha: 2026-12-25 · `aportes` · Predecesor: #1170 · Origen: R7 la dejó anotada como sin cubrir
- Resultado observable: una prueba que falla si el pedido de pagar una cuota deja un pago después de su plazo.
- Kill-test: sin `aportaya.plazo-del-pedido`, la prueba de la cuota trabada no termina en su plazo.

## Alcance
- IN: una clase de prueba. OUT: código de producto; si la prueba encuentra algo, se suma acá.
- Ambigüedades: ninguna.

## H1 — La cuota también se corta
**CA:** Dado un pedido que pasó su plazo, cuando la cuota se destraba o la billetera contesta, entonces no hay pago, y repetir con la misma clave paga una vez. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — La prueba
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cuota trabada y saldo lento | Ningún pago; repetir paga una vez | `*CU21TopeDeDuracion*` | TODO |
| H1.S1.M2 | Regresión | 0 fallas | `aportes`, `testBarrido` | TODO |
