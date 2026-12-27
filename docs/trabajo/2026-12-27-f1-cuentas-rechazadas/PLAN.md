# Plan — La cuenta de cobro rechazada se corrige, y el operador decide la cuenta que miró

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-26-s4-dinero-app` (`c17f07b45`)
- Resultado observable: quien tiene una cuenta rechazada la corrige con un código nuevo; el operador ve los datos antes de decidir y su
  decisión solo vale para lo que vio.
- Kill-test: mirar una cuenta, corregirla después de otro rechazo y decidir con lo mirado al principio: si queda VERIFICADA, no está hecho.

## Alcance
- IN: `c17f07b45`; entregas (contrato, servicio), pantalla de cuentas destino del backoffice, ejemplos del simulado, CU-18.
- OUT: la lista de cuentas por verificar (otra rama) y el nombre del titular en la pantalla (lo decide el dueño).
- Decisión: huella de la fila (SHA-256) en vez de una columna de versión: cubre cualquier dato de la cuenta.
- Ambigüedad: la pantalla no muestra el nombre del titular (regla 96.5.3). A confirmar con el dueño si el operador lo necesita.

## H1 — Se decide lo que se vio
**CA:** Dada una cuenta que cambió desde que el operador la miró, cuando decide, entonces 409 AP-CU18-20 y no se escribe nada.
**DoD:** pruebas con base y rol reales en verde, y en rojo sin el cambio; pantalla mirada. **Estado:** HECHO

### H1.S1 — Servidor, pantalla y código
**CA:** ninguna decisión sin huella; ninguna revisión con el código de otro rechazo. **DoD:** los comandos de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer la cuenta por decidir con su huella y su rastro | Se ve enmascarada y queda la lectura | `:servicios:entregas:integrationTest --tests '*CU18DecidirLoQueSeVio*'` → verde | HECHO |
| H1.S1.M2 | Comparar la huella con la fila bloqueada | Si cambió, AP-CU18-20 sin efecto | mismo comando → verde | HECHO |
| H1.S1.M3 | El código vale para un solo rechazo | El de antes da AP-CU18-18 | `… --tests '*CU18CorregirNoSalta*'` → verde | HECHO |
| H1.S1.M4 | La pantalla muestra la cuenta y manda la huella | Sin mirar no se decide | `ng test` de cuentas-destino y el e2e → verde | HECHO |

## H2 — Correcciones de la primera revisión
**CA:** toda cuenta rechazada tiene salida, y lo que se muestra por decidir se puede decidir. **DoD:** pruebas con base real, y en rojo
sin el cambio. **Estado:** HECHO

### H2.S1 — Servidor, aviso y pantalla
**CA:** los ocho avisos de la revisión, cerrados. **DoD:** los comandos de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Rechazada sin decisión de operador → PENDIENTE sin referencia | La toman el verificador de prueba y un operador | `… --tests '*CU18RechazadaSinDecision*'` → verde | HECHO |
| H2.S1.M2 | Mirar y decidir usan la misma regla; consulta que cuenta las que no tienen decisión | Mirar rechaza lo que decidir rechaza | mismo comando, y `despliegue/diagnosticos/cuentas_rechazadas_sin_decision.sql` | HECHO |
| H2.S1.M3 | El operador ve el motivo del rechazo y qué cambió | Sin números completos ni nombre | `… --tests '*CU18QueCambio*'` → verde | HECHO |
| H2.S1.M4 | Aviso al titular en cada pedido | El mismo evento, un aviso; otro pedido, otro | `:servicios:notificaciones:integrationTest --tests '*AvisosDeMovimientosRepositorio*'` → verde | HECHO |
| H2.S1.M5 | Foco al aviso y a los datos; el error es de su cuenta | Visible y con foco en 390×700 | `ng test` de cuentas-destino y el e2e → verde | HECHO |
Decisión: el banco, el tipo y la moneda sobre los que se decidió se guardan en la decisión (tres columnas que admiten NULL). La fila de la
cuenta se corrige y la bitácora no la lee `entregas`; sin eso no se puede decir qué cambió. En las decisiones de antes quedan vacías y la
pantalla lo dice.

## Para unir con la lista de cuentas por verificar

`claude/f1-g1-banco-20261227` trae la lista. De este lado queda listo:

1. `PantallaDeCuentaDestino` recibe `elegida` (el identificador): lo pone, llama a `consultarCuentaPorVerificar` y decide con esa
   `huella`. La lista abre `<ap-pantalla-de-cuenta-destino [elegida]="fila.cuentaId" />` en vez de pasarle la fila entera.
2. `en_espera_desde` se escribe en `PedidoDeRevision.aplicar`, el único lugar por el que una cuenta vuelve a la cola, con los dos
   destinos (EN_REVISION y PENDIENTE), y se conserva en `VerificacionDeCuentaRepositorio.volverAPendiente`.
3. La lista no debería ofrecer lo que `CuentaDecidible` rechaza a quien mira (su propia cuenta, o la que rechazó).
4. Se borran de la pantalla el texto «Todavía no hay una lista…» y, si la lista es la única entrada, el campo del identificador.
