> **AVANCE: 10 / 10 — 100,0 %.**

# Reporte — «Pagada» solo cuando la plata se movió

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h12`, sobre #1040
- Peldaño de evidencia: `TESTED`, por HTTP y con el rol real de la base; `nucleo-financiero` y `aportes` por separado, unidos por su pacto

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Pagar con saldo responde `EN_PROCESO` y la cuota sigue pendiente. No sale «período recaudado» sin el débito | `*CU21PagoEnProceso*` | PASS |
| H1.S1.M2 | El débito la confirma una sola vez; el rechazo deja el pago `RECHAZADO` y la cuota como estaba | `*CU21PagoEnProceso*` | PASS |
| H1.S1.M3 | Con dos y con ocho pagos a la vez y plata para uno: una cuota pagada, y nadie leyó «pagada» antes | `*CU21PagosSimultaneos*` | PASS |
| H1.S1.M4 | La mora y el recargo esperan al pago en proceso. Si se rechaza, primero se ve pendiente | `*CU21PagoEnProceso*` | PASS |
| H1.S1.M5 | Contrato `aportes` 3.0.0: `estadoPago`, `pagoEnProceso`, AP-CU21-18 y 19 | `:servicios:aportes:webTest` | PASS |
| H1.S2.M1 | Si la billetera de la persona no puede pagar, `nucleo-financiero` contesta que no. Un pago rechazado no se debita después | `*CUConsumoDeAportesRechazos*` | PASS |
| H1.S2.M2 | Pacto del débito entre los dos servicios, las dos mitades | `*CUPactoDelDebitoConAportes*`, `*ConsumidorDeAportesAplicadosKafka*` | PASS |
| H1.S2.M3 | En sesión restringida no vale ver billeteras de terceros (P3 de R1) | `*BilleteraSaldoWeb*` | PASS |
| H1.S3.M1 | Sin respuesta de `nucleo-financiero` el pago sigue en proceso, se cuenta como trabado a los diez minutos y al volver se confirma | `*CU21PagoEnProceso*` | PASS |
| H1.S3.M2 | Regresión de los dos servicios: 1.928 pruebas, 0 fallas | los cinco corredores y cobertura | PASS |

Salida: `evidencia/pruebas.txt`.

## A medias
ninguna.

## Pendiente
ninguna microtarea.

## Dinero (regla 91.6)
| Punto | Dónde se ve |
|---|---|
| Asientos | No cambian. El débito y su asiento los hace `nucleo-financiero` como antes: debe `SALDO_USUARIOS`, haber `SALDO_GRUPOS`, por el importe de la cuota |
| Idempotencia | La misma cuota con ocho claves a la vez: un pago y un pedido de débito. El mismo aviso dos veces: una confirmación |
| Cuadre | Lo pagado de la cuota es igual a la suma de sus pagos vigentes (`CU21CompensaTest`) |
| Reversa | La de siempre. Si llega antes que la confirmación, se reintenta |
| Redondeo | No hay divisiones |

## Entre servicios (regla 98.8)
- Saltos: ninguno nuevo en el pedido de la persona. `aportes` pide el débito por evento y ahora también escucha el resultado.
- Orden de despliegue: indistinto. Con `aportes` nuevo y `nucleo-financiero` viejo, una billetera bloqueada deja el pago en proceso hasta actualizar.
- Qué queda inconsistente: entre el pedido y la respuesta, el pago figura «en proceso» en los dos lados. Son segundos con Kafka sano.

## Seguridad (regla 90.6)
- Amenaza: que el rechazo por billetera bloqueada le avise a la persona de una orden de la autoridad. Control: la API no muestra el motivo, y el evento dice `CUENTA_NO_OPERATIVA`, sin distinguir cuál.
- Amenaza: cobrar dos veces la misma cuota. Control: candado de la cuota y AP-CU21-18, con saldo y por QR.

## No cubierto
- Kafka y los dos servicios reales juntos: lo recorre T2.
- La app: la hace E2. Hasta que se actualice, muestra la cuota como pendiente después de pagar.

## Desvíos del plan
- `estadoPago` y `pagoEnProceso` vienen siempre, pero el contrato los declara opcionales: como obligatorios, el cliente Dart generado no dejaba compilar pruebas de la app que está en `dev` (lo vio E2).
- La cuota y su pago en proceso se leen en una sola consulta. En dos, un pago recién confirmado podía verse como «pendiente y sin pago» (lo vio E2).
- La prueba de `nucleo-financiero` caído se hizo sin broker: se controla cuándo contesta.

## Riesgos residuales
- Si el grupo no tiene billetera en esa moneda, no hay respuesta y el pago queda en proceso. Lo muestra la métrica `aportes_pagos_en_proceso_trabados`, y `docs/operacion/pago-en-proceso-trabado.md` dice qué hacer.
- Un pago rechazado de madrugada, con la gracia ya vencida, puede pasar a mora en la corrida de la 01:15 antes de que la persona lo vea.
- Mientras un pago está en proceso, el saldo que muestra la billetera todavía lo incluye.

## Decisiones y ambigüedades
- Para la puntualidad cuenta cuándo pagó la persona, no cuándo se debitó.

## Unión sobre #978 y dev (2026-12-25)
Evidencia: [evidencia/union-978.txt](./evidencia/union-978.txt). Cuatro servicios, 0 fallas. Esquema aplicado dos veces desde `dev` y desde `test`.

**La app de hoy contra este servidor falla de forma segura.** Leído en el código de la app y cubierto por pruebas que ya existen; no se tocó ninguna:

| Caso | Qué contesta el servidor | Qué hace la app de hoy | Prueba |
|---|---|---|---|
| Paga su cuota | 201, `estadoObligacion: PENDIENTE`, `estadoPago: EN_PROCESO` | «Aporte en proceso», sin festejo. Solo `PAGADO` dice que está pagado | app: `aporte_celebracion_test.dart` («pendiente, parcial, mora o vencida no celebran»); servidor: `CU21*` |
| No conoce `estadoPago` | Campo opcional nuevo | Lo ignora (`disallowUnrecognizedKeys: false`) | código generado del cliente |
| Vuelve a pagar mientras está en proceso | 422 AP-CU21-18, sin otro pago | Muestra el mensaje del servidor | servidor: `CU21*` |
| Le alcanza para una sola de dos | 422 AP-CU21-19 en la segunda | Muestra el mensaje del servidor | servidor: `CU21*` |
| El débito se rechaza después | La cuota sigue pendiente | No se entera sola: al volver a mirar, la ve pendiente | — |

Lo que pierde la app de hoy: no avisa cuándo terminó de acreditarse, y su texto menciona a la pasarela aunque pagó con saldo. Lo resuelve la rama `-h4` de E2. No se ejecutó la app contra este servidor.
