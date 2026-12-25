# Plan — Varios toques al pagar un QR muestran todos el mismo comprobante

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: ninguno, sale de `dev` 9046448f5 · Origen: P2 de T2
- Resultado observable: quien toca «pagar» varias veces ve su comprobante, nunca un error de un pago que sí se hizo.
- Kill-test: un envío queda esperando a `publicidad`, otro igual paga, y el primero recibe AP-CU12-09 «ya no está disponible».

## Hallazgos
- Se cobra una sola vez: eso no falla. `CobroPorQr.pagar` busca el pago previo al empezar; si otro envío con la misma clave lo hace mientras este espera, los controles que siguen ven el QR «USADO» y lo rechazan.
- Pasa igual con el QR de una persona y con el de un negocio.

## Alcance
- IN: volver a buscar el pago de esta clave antes de responder un rechazo. OUT: los controles, el contrato y el cobro.
- Ambigüedades: ninguna.

## H1 — El mismo comprobante
**CA:** Dado un pago ya hecho con una clave, cuando otro envío con esa clave iba a rechazarse, entonces devuelve ese comprobante. **DoD:** prueba en rojo y en verde, y regresión. **Estado:** HECHO

### H1.S1 — El arreglo
**CA:** un rechazo verdadero sigue siendo un rechazo. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducirlo sin azar | 422 AP-CU12-09 en `dev` | `*CU12TocarVariasVeces*` | HECHO |
| H1.S1.M2 | Arreglarlo | Negocio y persona devuelven el comprobante; otra clave sobre un QR usado se rechaza | `*CU12TocarVariasVeces*` | HECHO |
| H1.S1.M3 | Regresión | 0 fallas | cinco corredores | HECHO |
