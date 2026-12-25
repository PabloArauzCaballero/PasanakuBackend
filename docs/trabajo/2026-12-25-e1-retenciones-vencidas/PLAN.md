# Plan — El saldo apartado vuelve solo cuando vence

- Fecha: 2026-12-25 · `nucleo-financiero` · Predecesor: `6732add15` · Origen: condición 250 (TEST), reproducida por E3 con servicios reales
- Resultado observable: si el negocio no entrega, al vencer el plazo la persona recupera su saldo sin pedir nada.
- Kill-test: con la aplicación levantada y sin llamar a nada, una retención vencida sigue `VIGENTE` después de dos minutos.

## Hallazgos (leídos en el código)
- La liberación existe (`CU13RetenerSaldo.vencerCaducadas`) y nadie la ejecuta, ni en `dev`, ni en `test`, ni en `main`. Las pruebas la llamaban a mano.
- A quién le toca: a este servicio. Lo dice CU-13, paso 5a, y es el dueño de la retención.
- `publicidad` ya escucha el aviso: cierra la compra y devuelve el stock una sola vez.

| Quién retiene | Motivo | Vencimiento | ¿Se suelta sola? |
|---|---|---|---|
| Compra en la tienda (`publicidad`) | `COMPRA_A_ALIADO` | 7 días desde la compra | Sí, salvo que la entrega ya se haya confirmado |
| Retiro de persona o de negocio | `COMISION_PENDIENTE` con `ORDEN_RETIRO` | Ninguno | No: la cierra su orden (R-BIL-38) |
| Orden de inversión (`inversiones`) | `INVERSION_VOLUNTARIA` | 30 días, por política | **No**: la orden puede seguir viva, y `inversiones` no escucha el aviso |
| Bloqueo de autoridad | `ORDEN_AUTORIDAD` | Ninguno | No: la levanta quien la ordenó |
| Compra de un turno | `COMPRA_EN_MERCADO` | 30 días | Sí: la operación se retiró y ya nadie la puede pagar |
| La propia persona, por la API | los demás | 30 días, o la fecha pedida | Sí, salvo `DISPUTA` y `ANTIFRAUDE`, que las mira alguien |

Transferir y pagar por QR no retienen.

## Diseño
1. Un trabajo por minuto. Lee una tanda por orden de vencimiento y cierra cada una **en su propia transacción**: una que falla no frena a las demás.
2. Toma primero la billetera y después la retención, en el mismo orden que el pago, y vuelve a comprobar que siga vencida, vigente y sin entrega confirmada. Dos copias a la vez, o el pago en el medio: gana una.
3. A lo sumo 200 por corrida: lo acumulado sale en tandas.
4. Qué motivos se sueltan está en un `switch` sin rama por omisión: agregar un motivo obliga a decidirlo.
5. Con la billetera congelada o bloqueada por autoridad, no se suelta.
6. Medidas: vencidas que ya debían haberse soltado, vencidas que esperan a una persona, y la hora de la última corrida buena.

## Alcance
- IN: el trabajo, su consulta y sus medidas. OUT: `CU13RetenerSaldo` por dentro (E11 y T1), la alarma (E6, ALR-60) y `publicidad` (E3).
- Ambigüedades, a confirmar con la orquestadora:
  - **Compra en reclamo.** Hoy ninguna tabla dice que una compra está en reclamo: no hay forma de saberlo. Se suelta igual.
  - **Negocio frenado.** `nucleo-financiero` no lo sabe en esta base. Supuesto: la plata vuelve a quien compró, no al negocio, así que se suelta igual.

## H1 — La plata vuelve
**CA:** Dada una compra sin entregar, cuando pasa su plazo, entonces el saldo vuelve a estar disponible una sola vez, sin que nadie haga nada. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — El trabajo
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Corre solo | Con la aplicación levantada, la vencida se libera sin que la prueba llame a nada | `*CU13VencenSolas*` | TODO |
| H1.S1.M2 | Suelta solo lo que corresponde | Retiro, inversión, autoridad, disputa, antifraude, entrega confirmada, billetera congelada y las no vencidas siguen igual | `*CU13RetencionesVencidas*` | TODO |
| H1.S1.M3 | Las carreras | Contra el pago, contra la cancelación y con dos copias a la vez: una sola, y el saldo coincide con el libro | `*CU13RetencionesVencidas*` | TODO |
| H1.S1.M4 | Una que falla | No frena a las demás, y se ve en la medida | `*CU13RetencionesVencidas*` | TODO |
| H1.S1.M5 | Regresión | 0 fallas | `nucleo-financiero`, `testBarrido` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Al desplegar hay muchas viejas | Varias personas recuperan saldo a la vez | Consulta para contarlas antes, y 200 por minuto |
