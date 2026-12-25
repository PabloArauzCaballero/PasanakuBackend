# Plan — El comprobante del retiro del negocio con su fecha

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: hallazgo de E9 en pantalla («Pedido el 31 dic 1969»)
- Resultado observable: el comprobante de un retiro del negocio dice cuándo se pidió.
- Kill-test: pedir un retiro del negocio con el rol real del servicio devuelve la fecha vacía.

## Hallazgos
- `CU149RetirarSaldoDelSocio` relee `solicitada_en` con la sesión de la persona. La política de fila de `orden_retiro` solo le muestra las órdenes de SU billetera, y esta es del negocio: no ve la fila y la fecha queda vacía.
- Las pruebas de socios se conectan como dueño de la base, que no pasa por las políticas de fila: por eso no se vio.

## Alcance
- IN: leer esa fecha bien, y que las pruebas de socios usen el rol real. OUT: la política de fila (no se amplía), el contrato, la pantalla, los archivos de #1063.
- Ambigüedades: ninguna.

## H1 — La fecha real
**CA:** Dado un negocio con saldo, cuando quien lo administra pide un retiro, entonces la respuesta trae la fecha de la orden, y el reintento la misma. **DoD:** pruebas con el rol real. **Estado:** HECHO

### H1.S1 — Causa y arreglo
**CA:** la fecha sale de la orden. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Pruebas de socios con el rol real | `BaseDeSocios` usa `svc_nucleo_financiero`; se listan las que caen | `integrationTest --tests '*socios*'` | HECHO |
| H1.S1.M2 | Leer la fecha | Pedido y reintento la traen | `*CU149RetiroDelSocio*` | HECHO |
| H1.S1.M3 | Regresión | 0 fallas | cinco corredores | HECHO |
