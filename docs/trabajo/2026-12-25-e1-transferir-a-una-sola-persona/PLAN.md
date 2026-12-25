# Plan — Transferir por nombre exige que sea una sola persona

- Fecha: 2026-12-25 · Servicios: `grupos`, `nucleo-financiero` · Predecesor: ninguno · Origen: revisión de R4 en la condición 159 (TEST)
- Resultado observable: si el nombre no identifica a una sola persona de tus grupos, no se transfiere nada y se dice.
- Kill-test: con dos personas del mismo nombre en el grupo, transferir por nombre manda algo.

## Hallazgos
- La confirmación con segundo factor ya está atada a la cuenta que recibe, no al nombre: si al transferir el nombre lleva a otra, se rechaza (AP-CU12-16).

## Diseño
1. Una sola definición del nombre visible (`NombreVisible`), en la lista y en la búsqueda.
2. Al comparar no cuentan mayúsculas, tildes, espacios ni signos: dos nombres que se leen igual son un repetido. Una sola función (`NombreVisible.comparable`), que da lo mismo en cualquier base.
   Cuentan todas las personas que la lista muestra; solo puede recibir quien está activa.
3. A quién se puede encontrar lo sigue decidiendo la política de fila de quien pregunta, sin elevar (D1 de Pablo). Solo el nombre se lee como sistema, y es el que la lista ya muestra.
4. «Ninguna» y «más de una» dan la misma respuesta en la billetera: no sirve para averiguar quién tiene cuenta.

5. Repetir con la misma clave (condición 181): primero se busca si esa persona ya hizo esa transferencia. Si está, sale su comprobante sin resolver ni comparar el nombre. Antes de contestar «no hay destino» se espera a la que se esté haciendo con esa clave.
6. Que `grupos` no conteste no es un rechazo: 503 AP-CU12-21, se repite con la misma clave.

## Alcance
- IN: la búsqueda por nombre, el texto del rechazo y el reintento. Contrato 3.21.0, aditivo. OUT: elegir a la persona de la lista (#1138, PRODUCCIÓN).
- Ambigüedades: ninguna.

## H1 — Una sola persona o ninguna
**CA:** Dado dos personas con el mismo nombre visible, cuando se transfiere por nombre, entonces no se manda nada. **DoD:** los de abajo. **Estado:** EN CURSO

### H1.S1 — La búsqueda
**CA:** ídem. **DoD:** ídem. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Un solo nombre visible | Con o sin alias, parecidos, sin nombre, de un grupo ajeno | `*HomonimoAlTransferir*`, `*AliasDeTransferencia*` | TODO |
| H1.S1.M2 | Aparece otra entre ver y confirmar | No se mueve saldo ni se gasta el código; app vieja igual | `*CU12TransferenciaConfirmada*` | TODO |
| H1.S1.M4 | Repetir con la misma clave | Mismo comprobante y un solo débito con `grupos` caído, lento o el nombre repetido, inexistente o de otra persona; también con la primera sin confirmar | `*CU12TransferenciaRepetida*` | TODO |
| H1.S1.M3 | Regresión | 0 fallas | `grupos`, `nucleo-financiero`, `testBarrido` | TODO |
