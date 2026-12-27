# Plan — Una salida de plata termina en 20 segundos o no pasó

- Fecha: 2026-12-25 · `plataforma`, `nucleo-financiero`, `aportes` · Predecesor: corrida 4 (#1162) · Origen: E9 y la orquestadora, condición 181 (TEST)
- Resultado observable: pasados 60 segundos del último envío, «no figura» quiere decir que no se hizo.
- Kill-test: con la base trabada más de 20 segundos, el retiro termina igual cuando se destraba.

## Hallazgos (leídos en el código)
- No hay ningún tope. El gateway corta a los 15 s y el portal a los 30, pero eso no detiene lo que el servidor empezó: con la base trabada, el retiro se confirma cuando se destraba, minutos después.
- La espera de una conexión del pool son 30 s, por omisión.
- El filtro de idempotencia guarda la respuesta en otra transacción, después de la operación. Si el tope la alcanzara, un retiro hecho contestaría un error.

## Estándar usado
- PostgreSQL 16, «Client Connection Defaults»: `statement_timeout`, `lock_timeout` e `idle_in_transaction_session_timeout`. `transaction_timeout` recién existe en la 17: por eso el total lo lleva la aplicación y la base corta cada parte.
- Spring Framework, `DataSourceTransactionManager`: el tiempo de la transacción se aplica a cada sentencia; no mira el reloj antes del COMMIT, y eso se agrega.

## Diseño
1. El plazo empieza cuando el servidor toma el pedido, incluida la espera de una conexión y las preguntas a otros servicios.
2. Cada transacción recibe lo que queda. La base también: por transacción, porque hay un PgBouncer entre medio.
3. Justo antes del COMMIT se mira el reloj: vencido, se deshace.
4. Rodea la operación, no el guardado de su respuesta ni la reserva de la clave.
5. Si la base rechaza la operación recién al confirmar (una regla diferida, un choque entre transacciones), se sabe que no se hizo: sale su propio error. En duda queda solo lo que nadie contestó.
6. Vencido, 503 `AP-CU00-04` «no sabemos todavía» (`AP-CU00-02` ya es «en proceso»): la operación pudo tener una parte ya confirmada. Se repite con la misma clave.
7. Alcanza a todo pedido que trae `Idempotency-Key`. No a los trabajos ni a los avisos: nadie está esperando su respuesta.

## Alcance
- IN: retiro de persona y de negocio, transferencia, QR, compra (la parte de `nucleo-financiero`) y el pedido de pagar una cuota (`aportes`).
- OUT, declarado: el cobro de la cuota en sí y el pago automático corren por avisos, y la cuota se ve «en proceso» mientras tanto. Un pedido demorado antes de llegar al servidor: eso lo cierra la condición 194 (PRODUCCIÓN).
- Ambigüedades: ninguna. Los 20 y 60 segundos los aceptó la orquestadora.

## H1 — Hay un tope
**CA:** Dado un pedido que no terminó en 20 segundos, cuando la base se destraba, entonces no queda nada hecho, y repetirlo con la misma clave funciona. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — El tope
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El plazo en la transacción | Vencido antes del COMMIT, se deshace; sin plazo, todo igual; la base corta la espera de un bloqueo | `*GestorConPlazo*` | HECHO |
| H1.S1.M2 | El plazo en el pedido | Vencido, o cortado al confirmar, 503 y no 500; el guardado de la respuesta no lo sufre | `*FiltroDePlazo*` | HECHO |
| H1.S1.M3 | El retiro con la base trabada | No queda nada; repetir con la misma clave lo hace una vez | `*TopeDeDuracion*` | HECHO |
| H1.S1.M4 | El código nuevo, documentado | En el ADR-046, y sin otro uso en ninguna rama remota | `git grep AP-CU00-04` | HECHO |
| H1.S1.M6 | Rechazo al confirmar (P3 de R7) | Una restricción y un disparador diferidos salen con su error, no como duda | `*GestorConPlazo*` | HECHO |
| H1.S1.M7 | Los demás servicios | 0 fallas con la pieza apagada | `test`, `webTest` y `contractTest` de todos | HECHO |
| H1.S1.M5 | Regresión | 0 fallas | `plataforma`, `nucleo-financiero`, `aportes`, `testBarrido` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Algo legítimo tarda más de 20 s | Se corta y hay que repetir | Solo alcanza a pedidos con clave; el gateway ya los corta a los 15 |
