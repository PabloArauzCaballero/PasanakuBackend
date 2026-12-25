# Plan — El código del retiro del negocio vale solo para ese retiro

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: #1085 (`…-h20`) · Origen: condición 108 (PRODUCCIÓN, y antes de encender los retiros de negocio)
- Resultado observable: un código pedido para retirar 100 a una cuenta no sirve para retirar 1.000 ni para otra cuenta.
- Kill-test: con una evidencia de retiro sin importe ni destino se retira cualquier monto.

## Hallazgos
- El retiro de una persona ya ata la evidencia a cuenta, destino, importe, moneda y clave (`RetiroConfirmado`). El del negocio no: `CU149RetirarSaldoDelSocio` usa `verificado`, que no mira nada de eso.
- El portal ya recibe todo lo que hay que firmar: `consultarBilleteraDeSocio` trae `cuentaBilleteraId` y `cuentaBancaria.instrumentoId`.
- La evidencia se gastaba fuera de la transacción: si el retiro se rechazaba, había que pedir otro código.

## Diseño
1. La misma ligadura que la persona, con los datos que el SERVIDOR va a usar: la cuenta del negocio y su cuenta bancaria vigente.
2. Se valida antes de la transacción, sin gastarla; se gasta adentro, junto con la orden, y solo si el retiro es nuevo.
3. Si entre medio cambia la cuenta bancaria, la evidencia ya no vale.
4. Convivencia: `SOCIOS_RETIRO_EXIGIR_LIGADO=false` admite, solo en un perfil de prueba, la evidencia sin ligar que manda el portal de hoy. En producción ese valor impide arrancar. Una evidencia ligada a otra cosa no vale nunca.

## Alcance
- IN: `nucleo-financiero`, su contrato y configuración. OUT: el portal (E9): tiene que mandar `ligadura` al pedir el código; `verificado` en el alta de la cuenta del negocio.
- Ambigüedades: ninguna.

## H1 — El código vale para un retiro
**CA:** Dado un código pedido para un retiro del negocio, cuando se usa con otro importe, destino o clave, entonces se rechaza y no se retiene nada. **DoD:** por HTTP, con la firma verificada. **Estado:** HECHO

### H1.S1 — Los cambios
**CA:** ni un retiro sin confirmar. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Exigir la ligadura | Otro importe, destino, clave o persona: AP-CU11-07 y nada retenido | `*CU149RetiroConfirmado*` | HECHO |
| H1.S1.M2 | Gastarla una vez, con el retiro | Rechazado por saldo, el mismo código sirve; usado, no sirve para otro; repetir la clave devuelve la orden | `*CU149RetiroConfirmado*` | HECHO |
| H1.S1.M3 | Convivencia y guardia | Apagada admite sin ligar; en producción no arranca | `*CU149RetiroConfirmado*`, `*ArranqueProduccion*` | HECHO |
| H1.S1.M4 | Contrato y configuración | El contrato dice cómo se arma | `verificar_criterios.py` | HECHO |
| H1.S1.M6 | Que envíos de la misma clave no se traben (P2 de R5), en negocio y en persona | A la vez, unos con el código bueno y otros con uno malo: una orden y ningún error de la base | `*CU149RetiroConfirmado*`, `*CU11RetiroSimultaneo*` | HECHO |
| H1.S1.M5 | Regresión | 0 fallas | cinco corredores y `testBarrido` | HECHO |
