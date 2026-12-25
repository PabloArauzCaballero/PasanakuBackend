---
tags:
  - caso-uso
  - modulo/15-inversiones-voluntarias
  - modulo/10-billetera-custodia-y-dinero-electronico
codigo: CU-122
criticidad: alta
actores: [Sistema, Usuario, Aliado]
normas: [Trazabilidad del dinero, Idempotencia de dinero]
---

# CU-122 — Confirmar la posición sin duplicar el saldo

> **Objetivo.** Que cuando el aliado confirma, aparezca la posición (depósito o cuotas)
> y el importe deje de estar disponible **una sola vez**. Si algo se corta en el medio,
> lo peor que puede pasar es «retenido y sin posición todavía» —visible y
> reintentable—, **nunca** «posición sin débito».

> [!warning] Inversión de grupos DESACTIVADA y parámetros SINTÉTICOS
> Ver [[CU-120 Consultar productos de inversión y sus condiciones]]. El aliado de este
> caso es hoy un simulador (`herramientas/aliado_simulado`).

## Actores y disparador

- **Actor principal:** el sistema, que avanza la saga de la orden.
- **Actor secundario:** el titular, que ve su orden (`BILLETERA_VER`) o pide
  sincronizarla (`BILLETERA_OPERAR`). La orden de **otra persona no existe** para él.
- **Tercero externo:** el aliado, por el puerto `AliadoDeInversion`. La referencia de
  toda operación es el **id de nuestra orden**, estable en los reintentos.
- **Disparador:** se crea la orden ([[CU-121 Aceptar las condiciones y ordenar una inversión]])
  o llega `POST /inversiones/ordenes/{ordenId}/sincronizacion`.

## Precondiciones

1. Existe una orden propia (sesión == titular de la orden; si no, **AP-CU122-01**).
2. La orden está en un estado abierto (`CREADA`, `RETENIDA`, `ENVIADA`, `INCIERTA`) o ya
   `CONFIRMADA` con el débito pendiente.
3. Cada efecto sobre el libro ya existe como **intención persistida** (`instruccion_libro`)
   antes de pedirlo.

## Flujo principal

La saga avanza un paso idempotente a la vez (hasta seis por pasada, y se corta sola si
no hay progreso: el estado queda visible en vez de insistir en bucle).

1. `CREADA` → se aplica la instrucción `RETENER` en el libro (fuera de transacción) y
   la orden pasa a `RETENIDA`; evento `inversiones.saldo_reservado`.
2. `RETENIDA` → pasa a `ENVIADA` con una transición condicionada al estado (solo un
   actor la envía) y se le suscribe al aliado con la referencia estable.
3. Respuesta del aliado:
   - **confirmó** → paso 5;
   - **rechazó de forma definitiva** (sin haber registrado nada) → paso 7;
   - **pendiente** → la orden queda `ENVIADA`;
   - **no se sabe** (timeout, corte, respuesta sin firma válida) → `INCIERTA`. El saldo
     **sigue retenido**; jamás se interpreta un «no sé» como rechazo.
4. `ENVIADA` o `INCIERTA` se resuelven **consultando** al aliado por la referencia: si
   la conoce, se sigue con lo que dice; si no la conoce, nunca la recibió y se reenvía
   con la misma referencia; si no responde, queda `INCIERTA`. No se libera el saldo
   mientras no se sepa qué pasó.
   Mientras no se sepa, `ConsultaDeOrdenes` vuelve a preguntar sola: 1, 2, 4… minutos y después cada
   hora, sin dejar de insistir (A7).
5. **Confirmación.** Se exige que lo confirmado coincida con lo pedido: estado
   confirmado, monto igual al de la orden y posición externa informada; en un fondo,
   valor de cuota positivo y cuotas = monto / valor de cuota (seis decimales, hacia
   abajo); en un DPF, fecha de vencimiento informada. Si no coincide: **AP-CU122-02**,
   no se registra la posición y el importe sigue retenido. Si coincide, en **una
   transacción** la orden pasa a `POR_COBRAR`, queda guardado lo que dijo el aliado y nace la
   instrucción `DEBITAR`. **Todavía no hay inversión** (`R-INV-11`).
6. `POR_COBRAR` → se aplica `DEBITAR`: el libro convierte la retención en el débito
   definitivo (sale del disponible y del retenido en un solo movimiento). En la **misma
   transacción** en que se anota ese cobro nacen la posición (DPF con vencimiento y sin cuotas;
   fondo con cuotas, valor de entrada y marca máxima inicial igual al valor de entrada) y el
   comprobante de `SUSCRIPCION`, la orden pasa a `CONFIRMADA` y se escribe
   `inversiones.posicion_constituida`. Si el libro no responde, la instrucción queda pendiente y se
   reintenta con la **misma clave**: el importe sigue apartado, sin inversión ni rendimiento.
7. **Rechazo.** La orden pasa a `RECHAZADA`; si había una retención aplicada, se crea la
   instrucción `LIBERAR` y se aplica una sola vez (una operación nueva, no una edición
   del historial); evento `inversiones.orden_rechazada`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | El aliado confirma un importe **distinto** del pedido | `AP-CU122-02`: no hay posición y el importe sigue retenido |
| 3b | La respuesta se pierde (el aliado la registró y a nosotros nos llega un corte) | `INCIERTA`; el saldo sigue retenido; se **consulta** y no se reenvía a ciegas |
| 3c | El aliado está caído antes de recibirla | `INCIERTA`; al volver, la consulta dice que no la conoce y recién ahí se reenvía con la misma referencia |
| 6a | El libro está caído al debitar | `POR_COBRAR`: no hay inversión y el importe sigue retenido; al volver el libro se cobra una vez y recién ahí nace |
| A7 | El aliado no contesta | La orden **no vence** ni suelta la plata sola ([[CU-13 Retener y liberar saldo]]). Se le vuelve a preguntar con la misma referencia, y la persona ve «Estamos confirmando tu inversión» |
| A8 | Pasan 24 horas sin respuesta | Suena la alarma y Tesorería la puede cerrar: una persona pide (se invirtió o no, comprobante del aliado y motivo) y **otra** autoriza (`R-INV-12`). Si se invirtió, se cobra y nace como en 6; si no, se libera entera |
| A9 | El aliado contesta con un cierre pedido | Manda su respuesta y el pedido queda descartado. Mientras hay uno pedido, la orden no se vuelve a mandar |
| A10 | El aliado confirma después de haber devuelto la plata | Queda como diferencia a la vista de Tesorería. No se cobra ni se confirma sola |
| 7a | El aliado rechaza | `RECHAZADA` y lo retenido se libera exactamente una vez |
| — | Se sincroniza dos veces la misma orden | No duplica posición, comprobante ni débito |
| — | Una orden ajena | `AP-CU122-01`: ni se ve ni se sincroniza |

## Postcondiciones

- Efectivo + posición = saldo inicial: lo invertido ya no cuenta como disponible y no
  hay doble disponibilidad.
- Hay a lo sumo una posición por orden, un comprobante de suscripción y un débito.
- No hay inversión confirmada sin su cobro, y una orden se cobra o se libera, nunca las dos.
- Un estado intermedio (`RETENIDA`, `ENVIADA`, `INCIERTA`, `POR_COBRAR`) es visible para la persona
  con un mensaje claro.

## Contrato · `openapi/inversiones.yaml`

```ts
export const EntradaCU122 = z.object({
  claveIdempotencia: z.string().uuid().optional(), // opcional: la saga es idempotente por orden y estado, no por la clave
  ordenId: z.string().uuid(),           // en la ruta
}).strict()

export const SalidaCU122 = z.object({
  ordenId: z.string().uuid(),
  estado: z.enum(['CREADA', 'RETENIDA', 'ENVIADA', 'INCIERTA', 'POR_COBRAR', 'CONFIRMADA', 'RECHAZADA', 'CANCELADA']),
  posicionId: z.string().uuid().optional(),
  fechaValor: z.string().optional(),
  motivoRechazo: z.string().optional(),
  mensaje: z.string(),
}).strict()

export const ErroresCU122 = {
  ORDEN_INEXISTENTE: 'AP-CU122-01',
  CONFIRMACION_NO_COINCIDE: 'AP-CU122-02',
  IDEMPOTENCIA_CONTENIDO_DISTINTO: 'AP-CU122-03',
  OPERACION_EN_CURSO: 'AP-CU122-04',
  ORDEN_YA_RESUELTA: 'AP-CU122-05',
  TODAVIA_SE_CONSULTA: 'AP-CU122-06',
  CIERRE_YA_PEDIDO: 'AP-CU122-07',
  CIERRE_INEXISTENTE: 'AP-CU122-08',
  CIERRE_TERMINADO: 'AP-CU122-09',
  CUATRO_OJOS: 'AP-CU122-10',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `ORDEN_INEXISTENTE` | La orden no existe o es de otra persona |
| `CONFIRMACION_NO_COINCIDE` | Lo que confirma el aliado (monto, cuotas, posición externa, vencimiento) no coincide con la orden: no se registra la posición |
| `IDEMPOTENCIA_CONTENIDO_DISTINTO` | `POST /inversiones/instrucciones/reintento` y `POST /inversiones/ordenes/{ordenId}/cierres`: la clave ya se usó con otro contenido |
| `OPERACION_EN_CURSO` | `POST /inversiones/instrucciones/reintento`: otra corrida con esa clave sigue en curso |
| `ORDEN_YA_RESUELTA` | Se quiere cerrar a mano una orden que ya tiene desenlace, o dar por confirmada una que nunca se envió |
| `TODAVIA_SE_CONSULTA` | No pasaron 24 horas desde que se ordenó, o se quiere autorizar antes de un minuto del pedido: una consulta al aliado puede seguir en camino |
| `CIERRE_YA_PEDIDO` | La orden ya tiene un cierre esperando a la segunda persona |
| `CIERRE_INEXISTENTE` | No existe ese pedido de cierre |
| `CIERRE_TERMINADO` | El pedido ya se autorizó o se descartó |
| `CUATRO_OJOS` | Quien autoriza es quien lo pidió |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `ConfirmacionDeSuscripcion` | Exige que la confirmación del aliado coincida con lo pedido |
| Átomo | `Descomposicion.suscripcion` | Todo el importe es principal; sin interés, impuesto ni comisión |
| Molécula | `PosicionRepositorio` | Alta de la posición con las columnas propias de su tipo |
| Molécula | `ComprobanteRepositorio` | Comprobante inmutable de la suscripción |
| Molécula | `InstruccionRepositorio` · `AplicadorDeInstrucciones` | Intención persistida y aplicación idempotente en el libro |
| Molécula | `AliadoSimuladoHttp` | Suscribir y consultar por referencia, con firma verificada |
| Molécula | `DesenlaceDeOrden` | Las dos formas de terminar una orden: cobrar y que nazca la inversión, o liberar |
| Molécula | `ResolucionRepositorio` · `ConsultaDeOrdenRepositorio` | El cierre a mano y a cuál le toca que se vuelva a preguntar |
| Organismo | `CU122ConfirmarPosicion` | Avanza la saga un paso idempotente a la vez |
| Organismo | `CU122ConsultarOrdenes` | Vuelve a preguntar al aliado, con espera creciente |
| Organismo | `CU122ResolverSinRespuesta` | Dos personas de Tesorería cierran lo que el aliado no contesta |
| Página | `GET /inversiones/ordenes-sin-respuesta` · `POST /inversiones/ordenes/{ordenId}/cierres` · `POST /inversiones/cierres/{cierreId}/autorizacion` · `POST /inversiones/cierres/{cierreId}/descarte` | Las de Tesorería |
| Página | `GET /inversiones/ordenes/{ordenId}` · `POST /inversiones/ordenes/{ordenId}/sincronizacion` | Traduce y delega, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `inversiones.saldo_reservado` · `inversiones.posicion_constituida` · `inversiones.orden_rechazada` · `inversiones.instruccion_aplicada` | El reintento programado de las pendientes y la consulta de las que no tienen respuesta | `BILLETERA_VER` para ver · `BILLETERA_OPERAR` para sincronizar · `TESORERIA_OPERAR` para ver y cerrar las que no tienen respuesta |

**Reintento de las instrucciones pendientes (cableado).** Cuando el libro no responde, la instrucción queda
`PENDIENTE` con su intención persistida. `ReintentoDeInstrucciones` (cada minuto, con `@SchedulerLock`) las
reintenta con la **misma clave de idempotencia** del libro, así que repetir no mueve plata dos veces:

- **Espera exponencial con tope**, medida desde que la instrucción nació: el intento *n* no ocurre antes de
  la suma de `min(30 s × 2^k, 1 h)` para *k = 0..n*. El primero también espera: da tiempo a que termine el
  pedido que la creó.
- **Máximo de intentos** (12): pasado el máximo la instrucción **no se descarta**; el reloj deja de tocarla
  y queda contada como **atascada** en el medidor `inversiones.instrucciones.atascadas`, en el log y en el
  resultado de la corrida. `POST /inversiones/instrucciones/reintento` (`ADMIN_PLATAFORMA`) la reintenta
  a mano, sin esperas ni tope.
- **Plazo máximo del barrido** (45 s): si lo supera se corta entero (cada instrucción se aplica entera o no
  se toca), la corrida queda `PARCIAL` y el resto sigue pendiente para la próxima vuelta.
- **Visibilidad.** Cada vuelta con trabajo deja su fila en `corrida_trabajo` (cuándo, quién, resultado:
  aplicadas, rechazadas, siguen, esperando, atascadas, cortada); medidores `inversiones.instrucciones.pendientes`
  y `.atascadas`, y contador `inversiones.corridas`. Sin nada pendiente no se abre corrida.
- **Idempotencia del pedido.** La clave del reintento se reserva por operación: misma clave y mismo contenido
  devuelve el resultado guardado; otro contenido, `AP-CU122-03`; una corrida en curso, `AP-CU122-04`.

**Consulta de las órdenes sin respuesta.** `ConsultaDeOrdenes` corre cada minuto. Cada orden se toma con una escritura que
mueve su próxima consulta **antes** de preguntar: dos réplicas no preguntan por la misma. Una orden apartada y todavía no
enviada se manda solo con las inversiones abiertas (`INVERSIONES_ORDENES_HABILITADAS`). El medidor
`inversiones.ordenes.sin_respuesta` cuenta las que esperan, y `fn_ops_ordenes_sin_respuesta(24)` es la de la alarma.

El pedido de sincronizar **una orden** (`POST /inversiones/ordenes/{ordenId}/sincronizacion`) acepta la clave
pero no la necesita: la máquina de estados de la orden es la guarda de idempotencia (una orden ya resuelta no
se mueve), y la clave es opcional en el contrato.

## Interfaz

- **App:** detalle de la orden con su estado real y su mensaje; botón «Actualizar
  estado» que sincroniza. Pendiente de especificar en el frontend.
- **Backoffice:** Tesorería ve las órdenes sin respuesta con su antigüedad, pide el cierre con el comprobante del aliado,
  y otra persona lo autoriza o lo descarta. Cada titular que se muestra deja su rastro de lectura.

## Restricciones aplicables

`R-INV-04` · `R-INV-06` · `R-INV-11` · `R-INV-12`

## Evidencia que deja

`orden_inversion` · `posicion_inversion` · `comprobante_inversion` · `instruccion_libro`
· `resolucion_orden` · `registro_acceso_datos` · `corrida_trabajo` · `evento_dominio` (outbox). El movimiento de débito vive en el libro del núcleo.

## Criterios de aceptación

```gherkin
Dada la confirmacion del aliado
Cuando se procesa
Entonces nace la posicion, se elimina la disponibilidad del importe y efectivo + posicion = saldo inicial

Dado un aliado que confirma un importe DISTINTO
Cuando se procesa la confirmacion
Entonces AP-CU122-02: no hay posicion y el importe sigue retenido

Dado un aliado que rechaza
Cuando se procesa la orden
Entonces la orden queda RECHAZADA y lo retenido se libera exactamente una vez

Dada la respuesta PERDIDA (el aliado la registro y a nosotros nos llega un corte)
Cuando se procesa la orden
Entonces INCIERTA, el saldo sigue retenido, se CONSULTA y no se reenvia a ciegas

Dado el aliado CAIDO antes de recibirla
Cuando se procesa la orden
Entonces INCIERTA; al volver, la consulta dice que no la conoce y recien ahi se reenvia con la misma referencia

Dado el libro caido AL DEBITAR
Cuando se procesa la confirmacion
Entonces no hay inversion todavia y el importe sigue retenido; al volver el libro se cobra una vez y recien ahi nace la inversion

Dada una orden de OTRA persona
Cuando intenta verla o sincronizarla
Entonces AP-CU122-01: no existe para ella

Dado el libro caido al aplicar una instruccion
Cuando el reloj reintenta antes de que pase la espera
Entonces no la toca, y despues de la espera la aplica una sola vez

Dada una instruccion que supero el maximo de intentos
Cuando el reloj reintenta
Entonces no la toca y queda contada como atascada, y el reintento a mano la aplica

Dado un barrido de reintentos que supera su plazo maximo
Cuando corre
Entonces se corta entero, queda PARCIAL y el resto sigue pendiente

Dado el libro que vuelve
Cuando corre el trabajo de reintento del reloj
Entonces aplica lo pendiente y deja su corrida PROGRAMADO, y sin nada pendiente no abre ninguna

Dada una orden sin respuesta
Cuando corre el reloj
Entonces se consulta con espera creciente hasta una hora, sin dejar de insistir, y la persona ve que se esta confirmando

Dada una orden sin respuesta hace 29, 30 o 31 dias
Cuando el aliado por fin confirma
Entonces se cobra y nace la inversion una sola vez

Dada una orden que el aliado rechaza al volver a preguntarle
Cuando corre el reloj
Entonces se libera entera una sola vez

Dada una orden con 24 horas sin respuesta
Cuando dos personas de Tesoreria la cierran como no invertida con el comprobante
Entonces se libera entera una sola vez y la persona lo ve

Dada una orden con 24 horas sin respuesta
Cuando dos personas de Tesoreria la cierran como confirmada con el comprobante
Entonces se cobra, y la inversion nace con los datos del comprobante

Dado un cierre pedido
Cuando lo autoriza quien lo pidio
Entonces AP-CU122-10 y la plata sigue apartada, y la base tampoco lo acepta

Dado un cierre pedido como no invertida
Cuando el aliado contesta antes de autorizarlo
Entonces manda su respuesta y el pedido queda descartado

Dada una orden liberada a mano
Cuando el aliado la confirma despues
Entonces queda como diferencia a la vista, sin cobrar ni confirmar nada
```

Además, la prueba de reintento (sincronizar dos veces no duplica posición, comprobante
ni débito; la misma clave del reintento devuelve lo guardado; otro contenido o una corrida en curso se rechazan), la de concurrencia
(ocho reintentos simultáneos con la misma clave corren una vez), la de cuadre de los medidores y los rechazos de la base por `R-INV-04` (una posición incoherente con su
tipo) y `R-INV-06` (una instrucción al libro aplicada sin referencia, o con una clave de
idempotencia repetida).

## Decisiones abiertas

| ID | Qué falta | Dueño |
| --- | --- | --- |
| DR-INV-06 | Titularidad y custodia de las posiciones: a nombre de quién queda registrada la posición ante el aliado. El texto que la persona acepta hoy lo dice como **sintético** | Legal + proveedor |

El débito definitivo depende de una operación del núcleo que **hoy no existe en el
productor**: `cerrarRetencion(EJECUTADA)` no alcanza, porque el saldo se deriva de los
movimientos menos las retenciones vigentes. Ver
`evidencia/carril-D/contrato-requerido-nucleo.md`.

## Ver también

[[CU-120 Consultar productos de inversión y sus condiciones]] · [[CU-121 Aceptar las condiciones y ordenar una inversión]] · [[CU-123 Devengar y valorar una posición de inversión]] · [[CU-124 Solicitar el rescate de una inversión]] · [[CU-125 Liquidar el rescate y acreditar al titular]]
