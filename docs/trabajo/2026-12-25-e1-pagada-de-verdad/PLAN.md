# Plan — «Pagada» solo cuando la plata se movió

- Fecha: 2026-12-25 · Servicios: `aportes`, `nucleo-financiero` · Predecesor: #1040 · Origen: P2 de R1 en #1022
- Resultado observable: quien paga una cuota con su saldo lee «procesando» hasta que el débito ocurrió, y «pagada» recién entonces. Si el débito no ocurre, la cuota sigue pendiente.
- Kill-test: con Bs 100, dos cuotas de Bs 100 pagadas seguidas responden «pagada» las dos.

## Causa
`aportes` marcaba la cuota `PAGADO` y recién después le pedía el débito a `nucleo-financiero`. Si no se podía debitar, lo deshacía. En el medio, la persona leía algo falso, y el período podía darse por completo y disparar la entrega sin toda la plata.

## Estándar usado
Regla 91.3 («nada se promete antes de estar cobrado») y 98.3 (saga: lo irreversible al final). ISO 20022, `TransactionIndividualStatus`: un pago pasa por pendiente (`PDNG`) antes de liquidado (`ACSC`) o rechazado (`RJCT`). Por eso se usan tres estados que la base ya tenía (`EN_PROCESO`, `ACREDITADO`, `RECHAZADO`) en vez de una bandera.

## Diseño
1. El pago con saldo nace `EN_PROCESO`. La cuota no cambia y se emite el mismo `aportes.aporte_cobrado` de siempre, que es el pedido de débito.
2. Con `nucleo_financiero.aporte_aplicado`, el pago pasa a `ACREDITADO`, la cuota a `PAGADO` y, si corresponde, sale «período recaudado».
3. Con `nucleo_financiero.aporte_no_aplicado`, el pago pasa a `RECHAZADO`. La cuota nunca dejó de estar pendiente.
4. Mientras hay un pago en proceso: no se admite otro sobre la misma cuota, no corre la mora ni el recargo.
5. El QR y la transferencia bancaria no cambian: ahí la plata ya entró.

## Alcance
- IN: lo de arriba; restar del saldo los pagos en proceso; una cuenta que no puede pagar se rechaza en vez de quedar en espera; el P3 de R1.
- OUT: conectar el pago automático (PR siguiente); las pantallas (E2); el aviso a la persona (E12).
- Ambigüedades: ninguna de negocio.

## H1 — La respuesta dice la verdad
**CA:** Dado saldo para una sola cuota, cuando se pagan dos, entonces ninguna dice «pagada» hasta el débito, una termina pagada y la otra pendiente. **DoD:** pruebas con el rol real y regresión de los dos servicios. **Estado:** HECHO

### H1.S1 — `aportes`
**CA:** ningún camino marca pagado antes del débito. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El pago con saldo nace en proceso | Cuota pendiente, un pedido de débito, sin «período recaudado» | `:servicios:aportes:integrationTest --tests '*CU21PagoEnProceso*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Confirmar y rechazar | Una sola vez, en cualquier orden y repetido | `--tests '*CU21PagoEnProceso*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | Dos y ocho pagos a la vez con plata para uno | Uno pagado; ninguno dijo «pagada» antes | `--tests '*CU21PagosSimultaneos*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M4 | Mora y recargo esperan al pago en proceso | No pasa a mora; si se rechaza, sí al día siguiente | `--tests '*CU21PagoEnProceso*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | Contrato: `estadoPago` y `pagoEnProceso` | La app distingue los tres casos | `:servicios:aportes:webTest` | HECHO (`evidencia/pruebas.txt`) |

### H1.S2 — `nucleo-financiero`
**CA:** todo pedido termina en un sí o en un no. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Una billetera de la persona cerrada o congelada se rechaza con aviso | `aporte_no_aplicado`, motivo `CUENTA_NO_OPERATIVA` | `:servicios:nucleo-financiero:integrationTest --tests '*CUAporteNoAplicado*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S2.M2 | Pacto del sí y del no con `aportes`, las dos mitades | El ejemplo se cumple de los dos lados | pruebas de pacto | HECHO (`evidencia/pruebas.txt`) |
| H1.S2.M3 | En sesión restringida no vale ver billeteras de terceros (P3 de R1) | 403 | `webTest --tests '*BilleteraSaldoWeb*'` | HECHO (`evidencia/pruebas.txt`) |

### H1.S3 — Cierre
**CA:** nada de lo existente se rompe. **DoD:** gates. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Con `nucleo-financiero` caído en el medio | Sigue «procesando»; al volver, se cobra una vez | `--tests '*CU21PagoEnProceso*'`, sin broker (el recorrido con Kafka y los dos servicios es de T2) | HECHO (`evidencia/pruebas.txt`) |
| H1.S3.M2 | Regresión | 0 fallas | los cinco corredores de los dos servicios | HECHO (`evidencia/pruebas.txt`) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un pedido se pierde y el pago queda en proceso para siempre | La persona no puede pagar esa cuota | Entrega «al menos una vez» y cola muerta que ya existen; métrica de pagos en proceso viejos |
| Pagos ya acreditados al desplegar | Su confirmación llega con el código nuevo | Un pago `ACREDITADO` se deja como está; la compensación vieja sigue funcionando |
