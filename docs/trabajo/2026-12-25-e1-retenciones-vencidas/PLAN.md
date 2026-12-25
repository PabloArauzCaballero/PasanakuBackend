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
2. Toma la billetera, como el pago, y después la retención **sin esperarla** (`SKIP LOCKED`), y vuelve a comprobar que siga vencida, vigente y sin entrega confirmada. Dos copias a la vez, o el pago en el medio: gana una. No espera porque la cancelación toma primero la retención y después la billetera: con la primera versión, que sí esperaba, la prueba de carreras se trabó de verdad.
   - **La de una compra espera un margen de 24 horas** (`APORTAYA_RETENCION_VENCIMIENTO_MARGEN`). El negocio pudo entregar a tiempo y `publicidad` no llegar a decirlo por una caída: soltarla ahí le daría a quien compró el producto y la plata. `publicidad` reintenta sin límite de veces, cada 30 segundos al principio y como mucho cada 30 minutos; por eso el servicio no arranca con menos de una hora. Las demás no esperan.
   - Lo que queda: una caída que tape desde la entrega hasta pasado el margen (casi un día entero). Antes de volver de una así, se arranca apagado (punto 7) y se resuelven primero las entregas sin pagar.
3. A lo sumo 200 por corrida: lo acumulado sale en tandas.
4. Qué motivos se sueltan está en un `switch` sin rama por omisión: agregar un motivo obliga a decidirlo.
5. Con la billetera congelada o bloqueada por autoridad, no se suelta.
6. Medidas: vencidas que ya debían haberse soltado, vencidas que esperan a una persona, y la hora de la última corrida buena. La que está en su margen no cuenta como atrasada.
7. `APORTAYA_RETENCION_VENCIMIENTO_CRON=-` lo apaga sin tocar código; el servicio arranca igual.

## Alcance
- IN: el trabajo, su consulta y sus medidas. OUT: `CU13RetenerSaldo` por dentro (E11 y T1), la alarma (E6, ALR-60) y `publicidad` (E3).
- Decidido por la orquestadora: una compra en reclamo, o de un negocio frenado, se suelta igual, porque la plata vuelve a quien compró. Hoy ninguna tabla de este servicio lo sabe.
- **Dónde va el freno del reclamo** cuando exista (condición 254): en `RetencionesVencidasRepositorio.tomar`, que decide con la billetera y la retención tomadas, y la misma condición en `siguientes`, que solo elige candidatas. Lo que frene ahí no se suelta por ningún otro camino de este trabajo.
- Las inversiones vencidas son la condición 260 (E11).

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
| H1.S1.M5 | El margen y el apagado | La entrega a tiempo que avisa 23 horas tarde se cobra; la que nadie entregó vuelve pasado el margen; con `-` no queda programado | `*CU13RetencionesVencidas*`, `*CU13VencimientoApagado*` | TODO |
| H1.S1.M6 | Regresión | 0 fallas | `nucleo-financiero`, `testBarrido` | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Al desplegar hay muchas viejas | Varias personas recuperan saldo a la vez | `evidencia/contar-antes-de-desplegar.sql`, 200 por minuto, y se puede desplegar apagado |
| Al desplegar hay entregas viejas sin pagar | El negocio entregó y no cobra | `evidencia/entregas-sin-pagar.sql` en la base de `publicidad`: tiene que dar cero antes de encenderlo |
