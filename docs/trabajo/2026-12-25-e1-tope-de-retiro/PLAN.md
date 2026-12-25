# Plan — El tope de retiro por día y por mes frena los retiros

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: ninguno, sale de `dev` 9046448f5 · Origen: condición 119 (TEST), hallazgo de R1
- Resultado observable: con un tope de 2.000 por día, la persona no puede sacar más de 2.000 en el día, lo pida de a uno o todo junto.
- Kill-test: dos retiros de 600 con un tope de 1.000 por día pasan los dos.

## Hallazgos (en `dev`)
- `SolicitudDeRetiro` compara contra el tope, pero nunca suma lo retirado: `acumularDentroDe` solo lo llaman recargar, transferir y pagar a un negocio. Del retiro solo rige el tope por operación.
- `CU40EvaluarLimites` calcula el día y el mes en UTC: en Bolivia el día cambiaría a las 20:00.
- El retiro de la persona y el del negocio pasan por el mismo `retenerYOrdenar`.
- Cerrar la billetera exige saldo cero (`CU16`): para vaciarla hay que retirar, por el mismo camino. No es una salida aparte.
- Rechazo (`rechazar`) y vuelta del banco (el reverso deja la orden `REVERSADA`) quedan en el estado de la orden.

## Diseño
Lo retirado **se calcula de las órdenes**, no se lleva en un contador aparte que haya que sumar y restar bien: es la suma de lo pedido en esa ventana, menos lo rechazado o reversado.
1. Al pedir, con la cuenta bloqueada: se escribe esa suma en `consumo_limite`, CU-40 la compara, se crea la orden y se vuelve a escribir. Todo en la misma transacción y con el mismo instante.
2. Rechazar o reversar cambia el estado de la orden: el cupo vuelve solo, una vez y en el día y el mes en que se había usado.
3. Los retiros anteriores al despliegue cuentan desde el primer pedido, sin migrar datos.
4. Una puesta al día contada deja escrito lo consumido para todos, para lo que se muestra.
5. El día y el mes son los de La Paz, **para todos los movimientos** (agregado por la orquestadora; E18 cedió `CU40EvaluarLimites` y `LimiteRepositorio`). La primera vez que se usa una ventana se parte de lo que dice el libro, no de cero: así, el día del cambio no se pierde ni se cuenta dos veces lo ya movido.
6. Qué límite rige se mira con la fecha de la base (UTC), que es la que pone el catálogo.
7. CU-40 admite el instante de la operación, que E6 necesita para las recargas.

## Alcance
- IN: retiro de la persona y del negocio; el cambio de día y de mes de recargar, transferir y pagar a un negocio. OUT: los montos (E18, condición 92); devolver el cupo en las reversas de los otros movimientos (PR aparte).
- Ambigüedades: ninguna.

## H1 — El tope frena
**CA:** Dado un tope por día o por mes, cuando los retiros juntos lo pasan, entonces el que lo pasa se rechaza y no se retiene nada. **DoD:** pruebas con PostgreSQL y regresión. **Estado:** HECHO

### H1.S1 — Los cambios
**CA:** ni un centavo de más. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Medirlo en rojo sobre `dev` | Los retiros pasan el tope | `*CU11TopeDelRetiro*` sin el arreglo | HECHO |
| H1.S1.M2 | Sumar y comparar al pedir | Por monto y por cantidad, día y mes; 10 a la vez no pasan el tope | `*CU11TopeDelRetiro*` | HECHO |
| H1.S1.M3 | Devolver | Rechazado o reversado, vuelve una vez y en su ventana | `*CU11CupoDelRetiroVuelve*` | HECHO |
| H1.S1.M4 | Medianoche y fin de mes en La Paz | 23:59 y 00:00 son días distintos; las 20:00 no | `*CU11CupoDelRetiroVuelve*` | HECHO |
| H1.S1.M5 | El negocio | El mismo freno | `*CU149TopeDelRetiro*` | HECHO |
| H1.S1.M6 | Puesta al día contada | Deja escrito lo consumido; dos veces da lo mismo | `*CU11CupoDelRetiroVuelve*` | HECHO |
| H1.S1.M8 | Medianoche y fin de mes de los otros movimientos, y el día del cambio | 19:59, 20:01, 23:59, 00:01 y fin de mes; lo ya movido cuenta una vez | `*CU40HoraDeLaPaz*` | HECHO |
| H1.S1.M9 | Lo que encontró R5: reverso anotado, medianoche exacta y cambio de nivel | Las tres con su prueba | `*CU11CupoDelRetiroVuelve*`, `*CU40HoraDeLaPaz*` | HECHO |
| H1.S1.M7 | Regresión | 0 fallas | cinco corredores | HECHO |
