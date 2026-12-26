# Plan — Ninguna carga de saldo pagada se pierde (condición 123, partes d y e)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h18` · Predecesor: #1079 (de ahí salen la cuenta 2.1.04 y la pantalla)
- Resultado observable: si alguien paga el QR de una carga sobre la hora o después, el saldo le llega igual. Lo que no se puede acreditar queda en el libro y en la pantalla de Tesorería.
- Kill-test: una orden vencida que el banco dice que cobró. Hoy nadie vuelve a preguntar y no queda registro.

## Alcance
- IN: `nucleo-financiero` (seguir preguntando por las vencidas, acreditarlas, registrar lo que no se puede, resolver entre dos personas) y la pantalla de Tesorería de #1079.
- OUT: el aviso firmado (a, b), el adaptador real (c) y la conciliación (f). A dónde vuelve la plata que no se puede acreditar espera al usuario: no hay acción para devolverla.

## Hechos
| Hecho | Dónde |
|---|---|
| Solo se pregunta por órdenes no vencidas | `OrdenRecargaRepositorio.java:161-163` |
| Una orden vencida que resulta pagada deja una discrepancia, sin asiento | `RecargasConProveedor.java:183` |
| Si el tope no deja acreditar, se deshace todo y la orden vence: mismo final | `CU10RecargarSaldo.java:254` |
| La consulta corre dentro de una transacción que tiene tomada la orden | `CU10ConsultarRecargasPendientes.java:119` |

## Decisiones
| Decisión | Por qué |
|---|---|
| Lo registra y lo resuelve `nucleo-financiero`, no `aportes`; la pantalla es la misma | La orden y la billetera son suyas (98.1). Pasarlo por `aportes` agrega saltos sin ganar nada |
| Preguntar cada 15 minutos durante 72 horas; la hora de la última pregunta va en la base | La mayoría de las vencidas son abandonadas: hacerlo cada 10 segundos ahogaría a la pasarela |
| Topes y fecha del movimiento con el día en que la persona pagó | Pedido de la orquestadora; E18 confirmó que la UIF usa esa fecha |
| Se decide si se puede acreditar antes de escribir, sin lanzar | Un error adentro deshace la transacción que tiene la orden, y con ella el registro |
| Aprobar entre dos no salta un tope | Un tope legal no se exceptúa: si la persona sube de nivel, entra; si no, sigue pendiente |

## H1 — Lo pagado siempre queda
**CA:** Dada una orden vencida que el banco confirma, cuando se pregunta, entonces se acredita una sola vez; si no se puede, queda registrada con su asiento. **DoD:** abajo. **Estado:** HECHO

SIMULACION-65 (no hay pasarela real): aceptado = confirmada con la orden vencida. limite = repetida, dos réplicas a la vez, paga justo al vencer, a las 72 horas. invalido = otro importe, billetera bloqueada, tope superado, orden cerrada, segundo pago, proveedor caído.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir | La orden vencida y pagada no se acredita ni se registra | prueba en rojo | HECHO |
| H1.S1.M2 | Acreditar la vencida, con el día en que se pagó | Un solo abono; topes y fecha de ese día | prueba con base | HECHO |
| H1.S1.M3 | Seguir preguntando 72 horas | Una vez cada 15 minutos por orden, aun con dos réplicas | prueba con base | HECHO |
| H1.S2.M1 | Tablas y R-BIL-42 | Lo recibido no se edita; quien propone no aprueba | base real | HECHO |
| H1.S2.M2 | Registrar lo que no se puede acreditar | Una fila y un asiento por pago, con su motivo | prueba con base | HECHO |
| H1.S2.M3 | Resolver entre dos personas (CU-174) | Acreditar o anular, con su contra-asiento | web y base real | HECHO |
| H1.S3.M1 | Pantalla de Tesorería | Cuotas y cargas en el mismo lugar | capturas en tres anchos y dos temas | HECHO |
| H1.S4.M1 | Suites, guardias, recorrido real, reporte y PR | En verde | suites | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| E18 está cambiando el chequeo de topes | Coordinado; el cambio es agregar el instante |
| Choque con E1 en las recargas | Le avisé qué archivos toco |
