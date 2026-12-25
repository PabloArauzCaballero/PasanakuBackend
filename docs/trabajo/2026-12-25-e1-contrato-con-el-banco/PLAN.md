# Plan — Antes de conectar un banco real: guardar, después pedir, y nunca dos veces

- Fecha: 2026-12-25 · `plataforma`, `nucleo-financiero` · Predecesor: condición 133 (#1125) · Origen: condición 175 (PRODUCCIÓN)
- Resultado observable: hay un solo contrato para mandar plata por un banco, y todo adaptador y todo el que lo use tiene que pasar sus pruebas.
- Kill-test: el banco recibe un pedido de una orden que todavía no está guardada, o dos pedidos con claves distintas por el mismo retiro.

## Hallazgos (leídos en el código)
- El camino que corre guarda la orden `EN_PROCESO` en su transacción y recién después llama (`RetirosConProveedor.despachar`), con el id de la orden como clave.
- Quedaba un camino viejo que llamaba primero y guardaba después (`CU11RetirarSaldo.instruirPago`). Solo lo usaban pruebas.
- El puerto no le decía al banco a qué cuenta pagar.
- Un aviso sobre una orden sin mandar la pasaba a `EN_PROCESO`.
- ADR-058 (PX-2) ya decidió un puerto único para entregas, retiros y garantía.

## Diseño (acordado con E4)
1. `BancoPagador` en `comun-dominio`: `pedir(clave, importe, destino)` y `consultar(clave)`. No contestar, o contestar algo que no se puede creer, nunca es un rechazo. La rechazada trae motivo.
2. Un aviso solo hace consultar. Así repetido o fuera de orden no cambia nada.
3. Dos contratos de prueba en `comun-pruebas`: `ContratoDelBancoPagador` para cada adaptador y `ContratoDeQuienPagaPorBanco` para quien manda la plata. Este mira la base por otra conexión en el momento en que el banco recibe el pedido.
4. Hablarle al banco dentro de una transacción es un error que corta (`IllegalStateException`).
5. La clave se busca antes de mirar la bandera, la cuenta y el código: contestar «no se puede» sobre un retiro que salió haría pedirlo otra vez.
6. El portal puede perder la clave: el aviso de «retiro igual» que ya tenían las personas vale también para el negocio, con la billetera bloqueada.
7. Se borra el camino viejo con su puerto, sus dobles y su trabajo.

## Alcance
- IN: retiros de personas y de negocios. OUT: entregas (E4), el adaptador de un banco real (no hay ninguno contratado).
- Ambigüedades: qué banco y qué guarda de sus claves. El contrato exige que recuerde la clave mientras la orden siga abierta; hay que pedírselo por escrito.

## H1 — Un solo contrato
**CA:** Dado un pedido repetido, una respuesta perdida, un rechazo tardío o un aviso repetido o fuera de orden, cuando se procesa, entonces la plata sale una vez o ninguna. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — El contrato y quien lo cumple
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El puerto | Compara clave, importe y moneda; un estado incoherente no se construye | `*BancoPagador*` | HECHO |
| H1.S1.M2 | Los dos adaptadores que hay | El doble en memoria y el del proceso simulado pasan el contrato | `*Contrato*` en `nucleo-financiero` | HECHO |
| H1.S1.M3 | Quien manda la plata | Persona y negocio pasan el contrato, con la base real | `*ContratoConElBanco*` | HECHO |
| H1.S1.M4 | Sin el camino viejo | No queda `instruirPago` | `grep -rn instruirPago servicios` | HECHO |
| H1.S1.M6 | Un negocio repite un retiro con la misma clave (condición 181) | Sale el mismo aunque cambie la cuenta, el rol o la bandera; quien no puede ver los retiros no lo ve | `*CU149RetiroRepetido*` | HECHO |
| H1.S1.M7 | Un negocio pide un retiro igual a otro reciente con otra clave (R7 y E3) | 422 AP-CU11-25 y no sale otro, seguidos o a la vez; si dice que es otro, sale | `*CU149RetiroIgual*` | HECHO |
| H1.S1.M8 | Unión con la corrida 4 | Compila, verificadores en verde y regresión sobre la unión | `gen.sh` y M5 | HECHO |
| H1.S1.M5 | Regresión | 0 fallas | `nucleo-financiero`, `plataforma`, `testBarrido` | HECHO |
