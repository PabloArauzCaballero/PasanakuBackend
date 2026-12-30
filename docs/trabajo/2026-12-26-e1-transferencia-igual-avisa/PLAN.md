# Plan — Mandar dos veces lo mismo avisa antes de salir

- Fecha: 2026-12-26 · `nucleo-financiero` 3.42.0 · Predecesor: `27d9d86e0` (última unión, abierta) · Origen: condición 286 (TEST)
- Resultado observable: quien manda el mismo importe a la misma persona dos veces en cinco minutos recibe un aviso y decide.
- Kill-test: dos transferencias iguales seguidas, con claves distintas, salen las dos sin preguntar.

## Hallazgos (leídos en el código)
- La clave de idempotencia cubre el reintento con la **misma** clave. Con otra clave, la segunda salía sin aviso.
- Retirar ya lo resuelve (`SolicitudDeRetiro`, AP-CU11-25): mismo patrón y mismo campo, `esOtro`.
- `PagarAPersonaPorQr` termina en `CU12TransferirSaldo.ejecutar` y su contrato no puede confirmar: si el control fuera ahí, ese pago quedaría trabado. Va en `TransferenciaConfirmada`.

## Diseño
1. Con la clave tomada y antes de gastar la evidencia: si hay una igual y reciente, 422 AP-CU12-25 con cuál es. Nada se mueve, y confirmar sirve con la misma clave y el mismo código.
2. Igual: misma billetera de origen, misma de destino, mismo importe y moneda, hace menos de cinco minutos. El concepto no cuenta. **La que se pagó con el QR de esa persona también cuenta**: la plata salió dos veces igual.
3. Una reversada no cuenta. Con el reverso solo pedido, sí.
4. Dos a la vez se turnan con un candado propio, no con la billetera: las dos billeteras se toman en orden de identificador, y adelantar una trabaría a dos personas que se mandan a la vez.
5. La ventana (cinco minutos) la fijó la orquestadora.

## Alcance
- IN: `transferirSaldo`. OUT: `pagarQr`, que no cambia; los dos QR estáticos son la condición 287 (PRODUCCIÓN). La cuota y el QR dinámico no lo necesitan: ya se consumen.
- Ambigüedades: ninguna.

## H1 — El aviso
**CA:** Dada una transferencia reciente, cuando se manda otra igual, entonces se avisa y la persona decide. **DoD:** los de abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — En el servidor
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Avisa y se confirma | AP-CU12-25 sin mover saldo ni gastar el código; con `esOtro`, la misma clave y el mismo código, sale | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*TransferenciaIgual*'` → 8 pruebas | HECHO |
| H1.S1.M2 | Cuándo avisa | Borde de los cinco minutos; otro importe u otra persona, no; reversada, no; misma clave, la original | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*TransferenciaIgual*'` → 8 pruebas | HECHO |
| H1.S1.M3 | A la vez | Seis iguales con claves distintas: sale una | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*TransferenciaIgual*'` → 8 pruebas | HECHO |
| H1.S1.M4 | El QR no cambia | Pagar dos veces el QR estático de una persona sigue saliendo | `*CU12PagoPorQrIgual*` | HECHO |
| H1.S1.M5 | Regresión | 0 fallas | `nucleo-financiero`, `testBarrido`, `lint`, `test:front` | HECHO (2026-12-30, plata-hecha): `nucleo-financiero` completo, `testBarrido`, `yarn lint` (12/12) y `yarn test:front` (17/17): 0 fallas. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12TransferenciaIgualTest.java:68`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una app vieja no conoce el código | Ve un rechazo y no puede mandar lo mismo hasta pasados cinco minutos | E2 suma la confirmación; no se mueve nada |
