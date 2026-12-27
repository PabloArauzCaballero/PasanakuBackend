# Plan — Varios toques al pagar la cuota no dicen «no te alcanza»

- Fecha: 2026-12-25 · Servicio: `aportes` · Predecesor: #1052 (e50dd4fce) · Origen: P2 de T2
- Resultado observable: con el saldo justo, quien toca «pagar» varias veces ve siempre su pago en proceso.
- Kill-test: un toque pregunta el saldo mientras otro igual paga, y recibe AP-CU21-19 por su propio pago.

## Hallazgos
- Se cobra una sola vez. `SaldoParaLaCuota` busca el pago de la clave ANTES de preguntar el saldo; si otro toque paga en ese momento, cuenta ese pago como «comprometido», o encuentra el saldo ya descontado (AP-CU21-03).

## Alcance
- IN: volver a mirar si la cuota ya tiene su pago antes de decir que no alcanza. OUT: el cobro, el contrato.
- Ambigüedades: ninguna.

## H1 — El mismo pago
**CA:** Dado un toque que se cruza con otro igual, cuando el saldo es justo, entonces los dos ven el mismo pago. **DoD:** rojo, verde y regresión. **Estado:** HECHO

### H1.S1 — El arreglo
**CA:** a quien de verdad no le alcanza se le sigue diciendo. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducirlo sin azar | Falla con #1052 | `*CU21TocarVariasVeces*` | HECHO |
| H1.S1.M2 | Arreglarlo | Misma clave: el mismo pago; otra clave: AP-CU21-18 | `*CU21TocarVariasVeces*`, `*CU21PagoEnProceso*` | HECHO |
| H1.S1.M3 | Regresión | 0 fallas | cinco corredores y `testBarrido` | HECHO |
