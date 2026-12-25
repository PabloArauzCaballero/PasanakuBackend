# Plan — Quien se retira deja de deber las cuotas que no habían vencido (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: #1048 (el ciclo termina)
- Rama: `claude/e11-libro-asientos-20261225-h9`. Segundo de tres PR; después va el pago de la devolución.
- Resultado observable: alguien se retira con la cuota del período en curso sin pagar; esa cuota queda anulada, no entra en mora, y
  el turno de los demás se entrega con lo que pusieron ellos.
- Kill-test: en `dev`, nadie escucha `grupos.participante_retirado`; la cuota pasa a mora con la persona afuera.

## Alcance
- IN: el oyente en `aportes`, el caso desordenado, el aviso de período recaudado, el pacto.
- OUT: las cuotas vencidas antes del retiro (se siguen debiendo); la devolución de lo aportado (PR 3); expedientes ya abiertos.
- Nota: el código se escribió antes que este plan, mientras corría el recorrido del PR 1. Es un desvío de la regla 20.

## H1 — Las cuotas de quien se fue
**CA:** Dado quien se retira debiendo una cuota que no venció, cuando `aportes` recibe el aviso, entonces esa cuota se anula sin mora.
**DoD:** pruebas con PostgreSQL y rol real, y un recorrido con servicios reales. **Estado:** HECHO

### H1.S1 — El oyente
**CA:** repetido o desordenado, el resultado es el mismo. **DoD:** `*CU65*` de `aportes`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Anular las que vencen desde el día del retiro; las vencidas quedan | Sin mora en las anuladas | `*CU21CuotasDelRetirado*` | HECHO |
| H1.S1.M2 | Con una parte pagada, la cuota queda en lo que se pagó | La plata sigue en el recaudo | ídem | HECHO |
| H1.S1.M3 | Si solo faltaba esa cuota, el período queda recaudado | Un solo aviso | ídem | HECHO |
| H1.S1.M4 | La apertura que llega después no le crea deuda a quien se fue | La cuota nace anulada | ídem | HECHO |
| H1.S1.M5 | Pacto y lectura del aviso | Lo incompleto se rechaza | `*PactoParticipanteRetirado*` | HECHO |
| H1.S1.M6 | (agregada, pedido de E1) Una cuota con un pago esperando el débito no se toca; se resuelve sola después | Rechazado: ANULADO; confirmado: PAGADO | `*CU21CuotasDelRetirado*` | HECHO |

### H1.S2 — Entrega
**CA:** nada se rompe. **DoD:** regresión, recorrido y PR. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Recorrido con servicios reales: se va debiendo la cuota en curso | ANULADO, sin mora, turno entregado | `ciclo_central_recorrido.py --con-retiro` | HECHO |
| H1.S2.M2 | Regresión, controles y PR | 0 fallos | suites y URL | HECHO |
| H1.S2.M3 | (agregada) El recorrido espera la confirmación del pago, que desde #1052 no es inmediata | No se lee la cuota antes de que el saldo se debite | el mismo recorrido | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una cuota ya pasó a mora antes de que llegue el aviso | Expediente abierto a quien se fue | Se anula igual; el expediente lo ve `garantia`. Consulta 8 del PR 1 |
