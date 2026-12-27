# Plan — El banco devuelve una entrega ya confirmada (condición 69)

- Fecha: 2026-12-25 · Rama: `claude/e6-observabilidad-proveedores-20261225-h13` · Predecesor: #1048 (turno entregado) y #1043 (billetera de la entrega)
- Resultado observable: si el banco devuelve la plata de un turno, la entrega vuelve a estar por pagar, el libro lo refleja y la persona se entera de qué dato corregir.
- Kill-test: hoy no hay forma de que el banco lo diga. `DEVUELTA_POR_BANCO` está en el contrato y ningún código lo escribe; un aviso sobre una orden acreditada se ignora.

## Alcance
- IN: `entregas` (aviso, estado, eventos, guarda de cuenta), el contra-asiento y la billetera en `nucleo-financiero` (acordado con E15), y el aviso en `notificaciones`.
- OUT: el turno en `grupos` (se acuerda con E11), emitir sola la orden nueva (decisión pendiente desde R10) y la app.

## Decisiones
| Decisión | Por qué |
|---|---|
| La orden queda `DEVUELTA_POR_BANCO` (final) y la entrega vuelve a `AUTORIZADA` | El estado ya existe en el contrato, y así una persona emite otra orden con todos los controles de siempre |
| Si la devolución llega antes que la confirmación, no se acredita ni se asienta nada | Esa plata nunca se dio por entregada; asentar y reversar en el mismo instante no agrega verdad |
| Una devolución parcial no mueve nada: abre una incidencia crítica | No se sabe qué pasó con el resto; adivinar es peor que preguntar |
| El asiento se reversa entero, con deducciones | Es el inverso exacto que exige el libro; el pago nuevo las vuelve a asentar |
| No se puede volver a pagar a la cuenta que el banco devolvió por un motivo definitivo | Volvería a rebotar |

## H1 — La plata que vuelve se ve en todos lados
**CA:** Dado un turno pagado y confirmado, cuando el banco lo devuelve, entonces la entrega queda por pagar, el libro tiene su contra-asiento, la persona recibe un aviso con qué
corregir y se puede pagar de nuevo, todo una sola vez. **DoD:** abajo. **Estado:** HECHO, salvo el turno en `grupos`, que es de E11

SIMULACION-65 (el proveedor real no existe; `grupos` y la billetera son de otras sesiones): aceptado = devolución firmada y completa. limite = repetida, antes que la confirmación, a la vez que
otra. invalido = parcial, orden inexistente, firma mala, orden anulada.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El aviso del banco distingue pago de devolución | Sin tipo sigue siendo pago; mal formado se rechaza | `ProveedorDeDesembolsoSimuladoTest` | HECHO |
| H1.S1.M2 | Esquema: datos de la devolución y orden devuelta no viva | La base rechaza una devuelta sin referencia; admite otra orden | base real | HECHO |
| H1.S1.M3 | Devolver una orden acreditada | Orden, entrega, historial y tres eventos, una vez | `CU28DevolucionDelBancoTest` | HECHO |
| H1.S1.M4 | Repetida, antes de la confirmación, simultánea, parcial, sobre orden cerrada | Ningún caso paga ni asienta dos veces | la misma clase y la de concurrencia | HECHO |
| H1.S1.M5 | No pagar de nuevo a la cuenta devuelta | 422 `AP-CU28-25` | prueba y contrato | HECHO |
| H1.S1.M6 | Las lecturas no la cuentan como recibida | Lo recibido y los indicadores bajan | base real | HECHO |
| H1.S2.M1 | Contra-asiento en el libro | Cuadra, una vez, y el segundo pago se asienta | prueba en núcleo y pacto | HECHO |
| H1.S3.M1 | La persona se entera | Un aviso con qué corregir, sin datos de la cuenta | prueba en notificaciones | HECHO |
| H1.S4.M1 | Turno en `grupos` | El turno deja de figurar cobrado | con E11 | DESCARTADO acá: lo hace E11 sobre #1048, por reparto de la orquestadora |
| H1.S4.M2 | Billetera del grupo | Vuelve la plata y el segundo pago la vuelve a sacar | con E15 | HECHO |
| H1.S5.M1 | Suites, guardias, recorrido con servicios reales, reporte y PR | En verde | suites | HECHO |
| H1.S2.M2 | El pago nuevo se distingue del repetido | Llega antes que la devolución y no se pierde | `CU24EntregaDevueltaEnBilleteraTest` | HECHO |
| H1.S2.M3 | La devolución tiene su propio oyente de Kafka | Un pago que se reintenta no impide leerla | núcleo apagado y vuelto a prender | HECHO |
| H1.S3.M2 | El aviso sale en todos los entornos | No depende de una consulta que no existe | recorrido real | HECHO |
| H1.S1.M7 | Las bases y semillas con una devuelta anterior se actualizan | `aplicar.sql` y las semillas, sin error | base nueva y existente | HECHO |
