# Banco: entregas devueltas, cuentas por verificar y a quién se transfiere — plan

Base: `b192dbb85`. Rama: `claude/f1-g1-banco-20261227`. Va en la tanda siguiente a la del domingo. El proveedor bancario sigue apagado
y no se cambia ningún interruptor.

Se trasladan solo los commits propios de cada pedido, adaptados a lo que la base cambió desde entonces.

## Qué ya existe y se reutiliza

- `AsentarConBilletera` (nucleo-financiero) ya asienta la entrega y mueve la billetera en una transacción.
- `CU28EjecutarDesembolso` y `RetomarEntregaFallida` ya deciden sobre una orden con dos personas.
- `ConsumidorDeMovimientosKafka` (notificaciones) ya avisa de los movimientos de plata: el aviso nuevo entra ahí.
- `MarcarTurnoCobrado` (grupos) ya cierra el turno con `entregas.turno_entregado`.
- La cola de cuentas rechazadas la cambia otro equipo (`claude/f1-cuentas-rechazadas-20261227`): no se toca esa decisión.

## Piezas

1. **El banco devuelve una entrega confirmada** (#1064 y #1078, juntos).
   - `entregas`: el retorno de una orden acreditada la deja devuelta, la entrega vuelve a autorizada y se emiten
     `entrega_reversada`, `desembolso_devuelto` y `turno_devuelto` por la bandeja de salida.
   - `nucleo-financiero`: contra-asiento y espejo del movimiento de billetera, en la misma transacción.
   - `grupos`: el turno y su período se reabren; decide la fecha si los avisos llegan al revés.
   - `notificaciones`: la persona se entera, una vez por pago devuelto.
2. **Cola de cuentas destino por verificar** (#1086).
3. **Transferir viendo a quién va** (lo que falta de #1138).

## Reglas del dinero

- Importes con moneda, `numeric`/`Dinero`, nunca `float`. Los asientos solo se agregan: una devolución es un contra-asiento.
- Idempotencia por hecho (entrega + número de pago) y no solo por identificador de evento.

| Caso | Qué tiene que pasar |
|---|---|
| La misma devolución dos veces | un solo contra-asiento y un solo aviso |
| Devolución antes de la confirmación | en el mayor se reintenta; en `grupos` queda anotada y la confirmación vieja no marca |
| Devolución parcial | no se aplica: queda para una persona, sin tocar el libro |
| Saldo ya gastado | nada a medias: va a la cola muerta |
| Aviso repetido o en otro orden | mismo resultado final |

## La regla de una orden devuelta (R-DES-10)

**Se libera solo cuando cada pago hecho o posible tiene su devolución.** Liberar es dejar que la entrega se pague con otra orden.

- **Pago hecho**: un intento exitoso o una referencia de pago informada por el banco, aunque no tenga su intento. Si las dos cuentas
  no coinciden, vale la mayor.
- **Pago posible**: un intento del que no se sabe si pagó (pendiente o sin respuesta).
- **Devolución**: una referencia de devolución distinta, de esa orden y por su importe. No cuentan la repetida, la que vino por otro
  importe (tampoco si después dice el de la orden) ni la que el banco ya usó en otra orden: esas quedan para conciliar.
- **Pago de otro importe**: frena por su lado. Ninguna devolución lo compensa, aunque lleguen de más; lo cierra solo una persona.

La cuenta es `máximo(hechos + posibles − devoluciones, 0) + pagos de otro importe sin cerrar`, y se libera con cero.

El aviso del banco trae la orden, el importe y la referencia de la devolución, pero no la del pago que devuelve. Por eso una
devolución se empareja con su pago por la orden y el importe, una a una.

La cuenta se define una sola vez, en `entregas.fn_des_pagos_sin_devolver`. La usan el servicio, para decidir, y el disparador, para
impedir. Mientras falte una devolución no se libera ni se resuelve sola ninguna incidencia: una orden sin confirmar queda `RETENIDA`; una
confirmada sigue `ACREDITADA`, con la entrega cobrada. `CU28CadaPagoConSuDevolucionTest` recorre la tabla: 0, 1 y 2 pagos; 0, 1 y 2
devoluciones; con y sin un intento sin desenlace; y los dos órdenes de llegada. `CU28PagoDeOtroImporteTest` recorre un pago de otro
importe con 0, 1 y 2 devoluciones, la repetida y la de otra orden.

En `nucleo-financiero`, el contra-asiento de la devolución se anota como devolución de su movimiento (R-BIL-51) en la misma transacción.

## A quién se transfiere (condición 159)

- `grupos` contesta por un compañero: una persona, ninguna o varias. Con varias no se elige: `AP-CU12-20`, y la persona la elige de la
  lista del grupo (destino `PARTICIPANTE`).
- Que `grupos` no conteste no es «nadie»: `AP-CU12-19`, se puede repetir con la misma clave.
- `grupos` no cuenta a quien pregunta. Si el nombre es solo el suyo, se le dice (`AP-CU12-21`).
- Un `grupos` anterior no tiene la ruta: por nombre se resuelve como antes. El orden de despliegue entre los dos no importa para la plata.

## Cómo unir con las cuentas rechazadas

La rama `claude/f1-cuentas-rechazadas-20261227` (entregas 7.0.0) agrega `consultarCuentaPorVerificar`, con una `huella` que la decisión
exige. Esta rama agrega la lista. No hay dos reglas iguales: una elige la cuenta y la otra la decide.

1. El esquema de la fila de la lista se llama `CuentaEnCola`, para no chocar con `CuentaPorVerificar` de la otra rama.
2. Al elegir una fila, la pantalla abre `consultarCuentaPorVerificar` con ese id y manda su `huella`; la fila sola no alcanza para decidir.
3. `CU18RegistrarCuentaDestino.pedirRevision` cambia de firma allá: la versión que quede tiene que escribir también `en_espera_desde`, o la
   cuenta vuelve a la cola sin su lugar.
4. Los archivos con cambios de las dos ramas: `entregas.yaml`, `CU18RegistrarCuentaDestino`, `CuentaDestinoRepositorio`,
   `CuentasBancariasController`, `pantalla-de-cuenta-destino` y sus textos. Los generados se rehacen.
5. Si la otra entra primero, el contrato de esta pasa a 7.1.0; si entra esta primero, 6.5.0 y después 7.0.0.

## Segunda revisión: lo que se ajusta

Cada punto lleva su prueba, que tiene que fallar antes del ajuste.

1. **Una entrega devuelta que ya no se vuelve a pagar no se reserva.** Lo dice `grupos`, que es quien sabe si el turno tiene dueño: el
   aviso `grupos.reparto_del_cierre` suma `sinNuevaEntrega`, las entregas devueltas cuyo turno quedó sin dueño (quien se retiró
   acreedor recupera lo que aportó, no la bolsa). `nucleo-financiero` reserva todas las demás. El campo es opcional: sin él, se reserva.
   - Se reparte recién cuando el libro muestra que esa entrega volvió; mientras tanto el cierre espera, a la vista.
   - Si el banco devuelve después del cierre, `grupos` manda otra vez el aviso con esa entrega y con quien se retiró. `nucleo-financiero`
     suma solo lo nuevo. Lo que esa persona ya recibió para completar esa bolsa se descuenta; si estaba pendiente, queda `ANULADO`.
   - Un turno devuelto que conserva dueño sigue en la lista de turnos: si no, esa persona perdería lo que falte de su bolsa.
   - Las dos mitades se prueban con el mismo ejemplo del pacto: `grupos` lo produce y `nucleo-financiero` lo aplica sobre su libro.
2. **Un aviso de pago se reconoce por su hecho, no solo por su referencia.** Una devolución con la misma referencia no cuenta como «ese
   pago ya se anotó», y un pago por el importe de la orden no tapa al mismo pago por otro importe.
3. **Un intento sin desenlace se puede aclarar.** «No ejecutada» (los códigos que ya usa `ReintentoDeDesembolso`) cierra un intento sin
   desenlace, uno por aviso, también en una orden `ACREDITADA` o `RETENIDA`. El aviso repetido no cierra otro: se marca por su
   identificador en la misma transacción. Después de cada aviso se recalcula: si una devolución ya anotada cubre lo que queda, se aplica.
   Un desenlace todavía desconocido no agrega un intento a una orden detenida.
   La conciliación de dos personas, para cuando el banco nunca aclara, va aparte: necesita permiso, pantalla y evidencia propios.
4. **Clientes Dart** de los contratos que cambiaron.
5. **La referencia de una devolución se valida antes de marcar**: si otra orden ya la usó, o pasa de los 80 caracteres de la columna, no se
   mueve nada y queda un caso para una persona. La que no entra en la columna no cuenta como devolución.
6. **Órdenes `DEVUELTA_POR_BANCO` de antes, sin datos**: consulta de solo lectura para contarlas y qué hacer con ellas, en el REPORTE.

## Tercera revisión: lo que se ajusta

1. **De quién es un turno devuelto lo decide si esa persona ya había cobrado al irse, no cómo quedó su cuenta.** Se puede quedar en cero sin
   haber cobrado. `solicitud_retiro` suma `ya_habia_cobrado`: lo que el ciclo decía en ese momento (`ciclo.yaCobro()`).
   - **Retiros de antes, sin el dato:** se completa cuando llega el primer aviso sobre un turno suyo, antes de que ese aviso cambie nada.
     `ACREEDORA` es siempre «no» (así la calculó el retiro). Las demás salen de dos hechos: cuándo se entregó algún turno suyo y cuándo
     `grupos` anotó que cobró. Los dos antes del retiro: «sí». Los dos después: «no».
   - **Si los dos hechos no coinciden o falta uno, queda sin dato.** El turno no tiene dueño, no se anula, no entra al reparto y el grupo
     espera; el trabajo de cada vuelta lo cuenta para que lo resuelva una persona.
   - Pruebas: neutra que no aportó, neutra que aportó lo que debe y deudora, cada una con y sin haber cobrado; y lo mismo sin el dato.
2. **Volver a mandar el aviso del cierre.** `nucleo-financiero` va antes que `grupos`. Si recibió un aviso con una versión que no lee
   `sinNuevaEntrega`, ese grupo espera hasta que se le mande otro. Un ajuste de `grupos` con fecha y hora vuelve a mandar, una sola vez,
   los avisos con `sinNuevaEntrega` anteriores a ese momento. Repetirlo no cambia nada: `nucleo-financiero` suma solo lo que no sabía.
3. **Tesorería ve los cierres que esperan un pago devuelto.** `listarCierresPorRevisar` suma el motivo `FALTA_PAGAR_UNA_ENTREGA_DEVUELTA`, y
   la pantalla lo muestra. El orden de pago no cambia: los demás siguen esperando.
4. **Prueba de un segundo aviso** con alguien ya liquidado, con deuda, y una cuota que llega después.
5. **La restricción de `ANULADO`** se quita una sola vez: el generador ya lo hace.
6. Al REPORTE, como condición antes de encender el proveedor: pedirle el número de intento en cada aviso.

## Últimos retoques

1. **El motivo de una entrega devuelta no ordena pagar**: dice que hay que pagarla de nuevo o confirmar de quién es. El código del contrato
   no cambia, solo el texto que se lee. En el REPORTE, qué hacer si `entregas` la rechaza con `AP-CU28-26`.
2. **ALR-72 para «no se sabe de quién es»**: cuántos grupos y desde cuándo, sin datos de personas. Función de solo lectura para el rol de
   las alarmas, procedimiento con la consulta y ensayo. Usa la misma regla que `grupos`, y una prueba compara las dos cuentas.
3. **«Una sola vez» depende del candado** del trabajo: se dice así, y que repetir un aviso no mueve plata.
4. **Dos pruebas**: una devuelta anotada en `sinNuevaEntrega` no figura como por pagar, y el pago nuevo que llega antes que la devolución
   del anterior no borra que la persona ya había cobrado.
5. La prueba que pregunta de quién es un turno lo hace con identidad de sistema.

## Verificación

Pruebas con PostgreSQL y rol de servicio reales, y Kafka real en la unión entre servicios; que fallen sin el cambio. Esquema aplicado dos
veces. `scripts/regenerar.sh --rapido` y todos los `scripts/verificar_*.py`.

## Riesgos

- Orden de despliegue: quien escucha va antes que `entregas`, y los temas nuevos se crean antes.
- Números de contrato: `nucleo-financiero` 3.49.0 (3.48.0 lo usa tarifas), `entregas` 6.5.0 y `grupos` 3.14.0 se contrastan con las otras ramas.
