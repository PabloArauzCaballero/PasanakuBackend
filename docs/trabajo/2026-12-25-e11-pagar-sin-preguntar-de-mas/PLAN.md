# Plan — Repetir una cuota ya pagada no depende de grupos, y a tarifas se le pregunta sin candado (E11, condición 182)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ninguno · Rama: `claude/e11-libro-asientos-20261225-h19`, sobre #1169 (8c647da7f)
- Resultado observable: quien repite el pago de una cuota (se cortó la respuesta, tocó dos veces) recibe el mismo pago aunque grupos esté caído.
  Y mientras tarifas tarda en cotizar la comisión de una orden de cobro, `aportes` no tiene ninguna transacción ni candado abierto.
- Kill-test: hoy, con grupos caído, la misma clave de un pago hecho responde 422 AP-CU21-07.

## Hallazgos
- `RutasDelCobroDeAportes.pagarCuotaConSaldo` pregunta a grupos si la cuota es de quien paga antes de mirar la clave.
- `pago.registrado_por` guarda quién pagó: alcanza para reconocer a la persona en su propia repetición.
- `CU21EmitirOrdenDeCobro.emitir` llama a tarifas dentro de la transacción y con el candado de la clave. El candado estaba para que dos
  toques a la vez no cotizaran a la vez: tarifas le contesta 409 al segundo.
- `emitir` no tiene todavía quien lo llame en producción: el cobro por QR está en construcción.

## Alcance
- IN: `aportes`: la repetición del pago con saldo, la emisión de la orden y el cliente de tarifas.
- OUT: el contrato HTTP (no cambia), el pago automático, `tarifas`.
- Ambigüedades registradas: ninguna.

## H1 — El reintento no pide nada de más
**CA:** Dado un pago hecho, cuando su dueño lo repite con grupos caído, entonces recibe el mismo pago y nada se cobra otra vez.
**DoD:** pruebas con PostgreSQL real y web. **Estado:** HECHO
### H1.S1 — aportes
**CA:** el del hito. **DoD:** las filas. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La repetición del dueño se contesta sin preguntar a grupos ni a núcleo | 200 con el mismo pago, los dos caídos | `CU21RepetirSinOtrosServiciosTest` | HECHO |
| H1.S1.M2 | La clave de un pago ajeno no contesta nada | Sigue el camino de siempre: grupos decide | las mismas | HECHO |
| H1.S1.M3 | A tarifas se le pregunta sin transacción | El doble comprueba que no hay ninguna abierta; seis toques, una orden y una cotización | `*CU21ComisionEnLaOrden*`, `*CU21ContraTarifasReal*` | HECHO |

## H2 — Cierre
**CA:** 0 fallos y reportado. **DoD:** suite de aportes y REPORTE. **Estado:** HECHO
### H2.S1 — Regresión
**CA:** el del hito. **DoD:** la fila. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Regresión de aportes | 0 fallos | suites | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin el candado, el segundo toque choca con el 409 de tarifas | La persona ve un error con la orden ya emitida | Se espera un momento y se vuelve a mirar la orden, pocas veces |
