# Plan — Pagar una cuota con un saldo que no alcanza

- Fecha: 2026-12-25 · Servicios: `aportes`, `nucleo-financiero` · Predecesor: hallazgo de A1 sobre `dev` d3d7f9ca5
- Resultado observable: quien paga una cuota sin saldo suficiente lee que no alcanza, y no queda ningún pago.
- Kill-test: con Bs 99,99, pagar una cuota de Bs 100 responde 201.

## Causa
`aportes` registraba el pago y respondía «pagada» sin preguntar el saldo. La plata la mueve después `nucleo-financiero`, que no podía debitar y avisaba para deshacer el pago. Nadie perdía plata, pero la persona creía haber pagado y podía caer en mora.

## Alcance
- IN: preguntar el saldo antes de cobrar; los dos rechazos; el pacto entre los dos servicios; que una cuenta suspendida pueda hacer esas dos lecturas.
- OUT: el control de `nucleo-financiero` al debitar y la compensación, que siguen igual; `grupos`.
- Ambigüedades: ninguna. Sin respuesta de `nucleo-financiero` no se cobra (regla 98.2.4, denegar por omisión).

## H1 — Con saldo insuficiente no se cobra
**CA:** Dada una cuota de Bs 100 y un saldo de Bs 99,99, cuando la persona la paga con saldo, entonces lee que no le alcanza y la cuota sigue pendiente, sin pago.
**DoD:** prueba HTTP con el rol real, en rojo antes y en verde después. **Estado:** HECHO

### H1.S1 — La comprobación
**CA:** se pregunta fuera de la transacción del cobro. **DoD:** pruebas dirigidas y servicios enteros. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir | 201 con saldo insuficiente | `:servicios:aportes:integrationTest --tests '*CU21SaldoInsuficiente*'` en rojo | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | Comprobar el saldo antes de cobrar | 99,99 y 0,00 rechazan (AP-CU21-03); 100,00 paga; sin respuesta, AP-CU21-15; el reintento no vuelve a preguntar | idem en verde | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | Pacto `aportes` → `nucleo-financiero`, las dos mitades | Los ejemplos se cumplen | `:servicios:aportes:test --tests '*SaldoDeQuienPaga*'` y `:servicios:nucleo-financiero:webTest --tests '*CuentaPropia*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M4 | Una cuenta suspendida puede leer su saldo para pagar lo que debe | 200 en esas dos lecturas; 403 en los movimientos | `:servicios:nucleo-financiero:webTest --tests '*BilleteraSaldo*'` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M5 | Regresión de los dos servicios | 0 fallas | `check webTest integrationTest` | EN CURSO: corre después de la de #991 |
