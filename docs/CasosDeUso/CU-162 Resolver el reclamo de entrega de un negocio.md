---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-162
criticidad: alta
actores: [Soporte, Cliente de una compra, Negocio]
normas: [ADR-075, Regla 91.4 (debido proceso), Regla 90.2.7 (rastro de lectura)]
---

# CU-162 — Resolver el reclamo de entrega de un negocio

> **Objetivo.** Que un negocio que entregó y no recibió el código no pierda la venta, y que el cliente no pierda su dinero sin que lo escuchen.

## Actores y disparador

- **Actor principal:** un operador con `TICKET_ATENDER`, que propone, y **otra persona** con `RECLAMO_DE_ENTREGA_CONFIRMAR`, que confirma. En la siembra ese permiso lo tiene solo Tesorería (decisión del dueño, 2026-12-30).
- **Actores secundarios:** el cliente de la compra y el negocio que reclama (desde su portal, en `publicidad`).
- **Disparador:** `publicidad.reclamo_de_entrega_abierto`, que sale solo cuando el núcleo ya congeló la retención.

## Precondiciones

1. La compra sigue retenida: el vencimiento de los 7 días no corre mientras el reclamo esté abierto.
2. Quien resuelve no es el cliente, ni quien abrió el reclamo, ni alguien de ese negocio.

## Flujo principal

1. Llega el reclamo. El servicio abre un ticket a nombre del cliente, con lo que dijo el negocio, y le avisa.
2. El cliente tiene 3 días hábiles para contestar. La fecha la fija `publicidad` (`responderHasta`), para que todas las pantallas digan la misma, y es el vencimiento del ticket.
3. El cliente contesta en el hilo, o desde su compra (`responderReclamoDeEntrega` en `publicidad`, que publica `publicidad.reclamo_de_entrega_respondido` y entra al hilo como un mensaje suyo): el reclamo pasa a `EN_REVISION` y corre el plazo normal de soporte. Su compra muestra en qué está y cómo terminó (`MiCompra.reclamo`). Desde la compra se contesta una sola vez y mientras nadie decidió; vencido el plazo todavía se admite.
4. Un operador toma el ticket, conversa y **propone** `NEGOCIO` o `CLIENTE` con un motivo. No se publica nada ni se mueve dinero.
5. Otra persona con `RECLAMO_DE_ENTREGA_CONFIRMAR` **confirma** (o rechaza, y se puede proponer de nuevo). Confirmar pide además el segundo factor (step-up atado al reclamo y su importe). Las dos salidas mueven dinero, así que las dos se confirman; rechazar no lo mueve y queda en una persona. Al confirmar, el cliente lee el motivo en el hilo.
6. Sale `conversaciones.reclamo_de_entrega_resuelto`. `publicidad` se lo pide al núcleo: pagar al negocio o liberar al cliente. La compra figura pagada recién cuando el núcleo devuelve la transacción.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El mismo evento llega otra vez | No abre otro reclamo ni otro ticket |
| 2a | El cliente no contesta | Al vencer se avisa al equipo y decide soporte. **Nunca se resuelve solo** |
| 4a | A favor del negocio, sin respuesta y con el plazo corriendo | 409 `AP-CU162-01` |
| 4b | Ya estaba resuelto o cerrado | 409 `AP-CU162-02`; repetir la misma resolución devuelve la que quedó |
| 4c | Quien resuelve es de ese negocio | 409 `AP-CU162-03` |
| 4d | El ticket no tiene un reclamo de entrega | 404 |
| 4e | Alguien quiere poner a esperar, resolver o cerrar el ticket con el reclamo abierto | 409 `AP-CU162-04` |
| 4f | Ya hay otra propuesta esperando confirmación | 409 `AP-CU162-05` |
| 5a | Se confirma algo que no está propuesto | 409 `AP-CU162-06` |
| 5b | Confirma quien propuso | 409 `AP-CU162-07`, y la base tampoco lo admite |
| 5c | El cliente contesta después de la propuesta | La propuesta se retira: se vuelve a proponer habiéndolo leído |
| — | El cliente muestra el código con el reclamo abierto | `publicidad.reclamo_de_entrega_cerrado`: se cierra sin resolución |
| — | El código se muestra mientras soporte confirma | Gana lo que se escribe primero en la compra. Si fue el código, la decisión que llega después no se ejecuta y el reclamo resuelto pasa a `CERRADO` sin resolución; si fue la decisión, el código recibe 409 `AP-CU162-08` |
| — | El interruptor `PUBLICIDAD_RECLAMOS_HABILITADOS` está apagado (por omisión) | No se abre ningún reclamo ni se llama al núcleo: 409 `AP-CU162-08` |

## Postcondiciones

- La resolución, su motivo, quién y cuándo quedan escritos una sola vez.
- Este servicio no mueve dinero ni conoce el saldo de nadie.

## Contrato · `openapi/conversaciones.yaml` 0.3.0

`resolverReclamoDeEntrega` (propone) y `confirmarResolucionDeEntrega`; del lado del negocio, `reclamarEntregaDeVenta` (`openapi/publicidad.yaml` 5.7.0). El reclamo viaja además dentro del ticket, del lado de la persona y del operador.

```ts
export const EntradaCU162 = z.object({
  resolucion: z.enum(['NEGOCIO', 'CLIENTE']),
  motivo: z.string().min(10).max(1000),
}).strict()

export const ErroresCU162 = {
  CLIENTE_EN_PLAZO: 'AP-CU162-01',
  RECLAMO_YA_TERMINADO: 'AP-CU162-02',
  RESUELVE_UNA_PARTE: 'AP-CU162-03',
  RECLAMO_SIN_RESOLVER: 'AP-CU162-04',
  PROPUESTA_PENDIENTE: 'AP-CU162-05',
  SIN_ESA_PROPUESTA: 'AP-CU162-06',
  CONFIRMA_OTRA_PERSONA: 'AP-CU162-07',
  YA_NO_ADMITE_RECLAMO: 'AP-CU162-08',   // publicidad
  SIN_CALENDARIO: 'AP-CU162-09',         // publicidad
  SIN_SEGUNDO_FACTOR: 'AP-CU162-10',
  RECLAMO_YA_RESPONDIDO: 'AP-CU162-11', // publicidad
  RECLAMO_YA_DECIDIDO: 'AP-CU162-12',   // publicidad
  MOTIVO_VACIO: 'AP-CU162-13',          // publicidad
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CLIENTE_EN_PLAZO` | A favor del negocio antes de que el cliente conteste o venza su plazo |
| `RECLAMO_YA_TERMINADO` | Ya tiene otra resolución, o se cerró porque la entrega se confirmó |
| `RESUELVE_UNA_PARTE` | Quien resuelve pertenece al negocio que reclama |
| `RECLAMO_SIN_RESOLVER` | Se intenta resolver o cerrar el ticket antes que el reclamo |
| `PROPUESTA_PENDIENTE` | Ya hay una resolución propuesta, distinta, esperando confirmación |
| `SIN_ESA_PROPUESTA` | Se confirma o rechaza algo que no está propuesto |
| `CONFIRMA_OTRA_PERSONA` | Confirma quien propuso |
| `YA_NO_ADMITE_RECLAMO` | La compra ya se entregó, se canceló o venció, o el núcleo no la congela |
| `SIN_CALENDARIO` | No hay calendario hábil cargado para calcular el plazo del cliente |
| `SIN_SEGUNDO_FACTOR` | Se confirma sin evidencia de segundo factor válida para esa persona, ese reclamo y ese importe |
| `RECLAMO_YA_RESPONDIDO` | Quien compró ya contó otra cosa desde su compra |
| `RECLAMO_YA_DECIDIDO` | Responde cuando ya se decidió o la entrega se confirmó |
| `MOTIVO_VACIO` | La respuesta es solo espacios |

## Contrato · `openapi/publicidad.yaml` 5.9.0

El negocio abre el reclamo con `reclamarEntregaDeVenta`; los códigos AP-CU162-08 y AP-CU162-09 son de ese contrato.
Desde 5.14.0 quien compró lo ve en `listarMisCompras` (`reclamo`) y contesta con `responderReclamoDeEntrega` (404 si la compra es ajena o no tiene reclamo).

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `ReclamoDeEntregaRepositorio` | La fila y su bloqueo |
| Organismo | `CU162AbrirReclamoDeEntrega` · `CU162ResolverReclamoDeEntrega` | Abrir, recibir la respuesta y cerrar; resolver |
| Borde | `ConsumidorDeReclamosDeEntregaKafka` | Los tres eventos de `publicidad`, una vez cada uno |
| Página | `RutasDeAtencion` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.reclamo_de_entrega_resuelto` · `conversaciones.ticket_respondido` | `publicidad.reclamo_de_entrega_abierto` · `publicidad.reclamo_de_entrega_respondido` · `publicidad.reclamo_de_entrega_cerrado` | `TICKET_ATENDER` propone · `RECLAMO_DE_ENTREGA_CONFIRMAR` confirma |

## Interfaz

- **App:** el hilo explica qué dice el negocio, hasta cuándo se puede contestar y que la compra no se puede cancelar mientras tanto.
- **Backoffice:** la ficha del ticket muestra el importe, lo que dijo el negocio, el plazo y las dos salidas.

## Restricciones aplicables

`R-TKT-05`

## Evidencia que deja

`reclamo_entrega` · `ticket_atencion` · `mensaje_ticket` · `evento_ticket`

## Criterios de aceptación

```gherkin
Dado un reclamo de entrega nuevo
Cuando el evento llega dos veces
Entonces hay un solo reclamo y un solo ticket del cliente, con el plazo que fijó publicidad

Dado un reclamo que espera al cliente
Cuando el cliente contesta en el hilo
Entonces pasa a revisión y corre el plazo de soporte

Dado un cliente que no contestó y todavía tiene plazo
Cuando soporte resuelve a favor del negocio
Entonces recibe 409 AP-CU162-01 y nada cambia

Dado un cliente que no contestó en su plazo
Cuando corre el control de vencidos
Entonces el equipo recibe el aviso y el reclamo sigue abierto hasta que alguien decida

Dado un reclamo de entrega abierto
Cuando el cliente o el operador intentan cerrar el ticket
Entonces reciben 409 AP-CU162-04

Dado un operador que también atiende ese negocio
Cuando resuelve el reclamo
Entonces recibe 409 AP-CU162-03

Dado un reclamo abierto
Cuando el cliente muestra el código y la entrega se confirma
Entonces el reclamo y el ticket se cierran sin resolución

Dado un reclamo en revisión
Cuando se proponen dos resoluciones distintas a la vez
Entonces queda una sola propuesta, y confirmarla dos veces saca un solo evento

Dado una propuesta
Cuando la confirma quien la hizo
Entonces recibe AP-CU162-07, nada se publica y la base tampoco lo deja

Dado una propuesta
Cuando otra persona confirma sin segundo factor o con el de otro
Entonces AP-CU162-10 y nada se publica

Dado una propuesta
Cuando otra persona la rechaza
Entonces no se mueve ni se publica nada y se puede proponer de nuevo

Dado una propuesta hecha sin respuesta
Cuando el cliente contesta después
Entonces la propuesta se retira y hay que proponer habiéndolo leído

Dado una compra sin entregar
Cuando el negocio reclama
Entonces primero se congela, se avisa una sola vez y la persona no puede cancelar

Dado una compra de un negocio
Cuando quiere reclamar quien compro o un ajeno
Entonces recibe 404 y solo reclama quien atiende sus ventas

Dado el nucleo caido
Cuando se abre el reclamo
Entonces no se avisa nada hasta que congela y lo retoma el trabajo

Dado una compra vencida o cerrada en el nucleo
Cuando se reclama
Entonces recibe AP-CU162-08 y no queda nada

Dado un reclamo decidido a favor del negocio
Cuando llega la decision dos veces
Entonces la compra queda PAGADA una sola vez con la transaccion del nucleo

Dado un reclamo decidido a favor del cliente
Cuando se ejecuta
Entonces queda LIBERADA, el stock vuelve una vez y la decision contraria se rechaza

Dado el nucleo caido al decidir
Cuando se ejecuta la decision
Entonces no hay pago ni aviso y el trabajo la termina despues

Dado un reclamo abierto
Cuando quien compro muestra su codigo
Entonces el reclamo se cierra sin decision

Dado el reclamo de entrega apagado
Cuando el negocio reclama
Entonces recibe AP-CU162-08, no queda nada y no se llama al nucleo

Dado un reclamo ya decidido
Cuando dos ejecuciones terminan a la vez
Entonces hay un solo aviso de terminado y la compra cambia una sola vez

Dado un reclamo entregado con el codigo
Cuando llega despues la decision a favor del cliente
Entonces no se anota ni se ejecuta y la compra queda PAGADA

Dado un reclamo abierto y sin decision
Cuando el codigo y la decision a favor del cliente llegan a la vez
Entonces gana uno solo y la compra y el reclamo cuentan lo mismo

Dado un reclamo ya resuelto por soporte
Cuando llega que la entrega se confirmo con el codigo
Entonces el reclamo y el ticket quedan cerrados sin resolucion

Dado una propuesta esperando confirmacion
Cuando se confirma y llega el cierre por codigo a la vez
Entonces el reclamo y el ticket terminan cerrados sin resolucion

Dado una compra sin reclamo
Cuando quien compro la mira o quiere responder
Entonces no ve ninguno y la respuesta es 404

Dado una compra con un reclamo abierto
Cuando quien compro cuenta que paso desde su compra, y lo repite
Entonces queda en revision, sale un solo aviso a soporte y el dinero sigue retenido

Dado una compra ajena
Cuando alguien quiere responder su reclamo
Entonces recibe 404 y nada cambia

Dado un reclamo abierto y el plazo vencido sin decision
Cuando quien compro responde
Entonces un texto en blanco se rechaza y uno escrito se admite

Dado un reclamo ya decidido
Cuando quien compro quiere responder
Entonces recibe AP-CU162-12, ve el resultado y no se le ofrece el codigo

Dado un reclamo abierto
Cuando llegan dos respuestas distintas a la vez
Entonces queda una sola y sale un solo aviso

Dado quien solo confirma
Cuando pide la ficha
Entonces solo la de un ticket con reclamo
```

## Ver también

- [[CU-160 Pedir ayuda y conversar con soporte]] · [[CU-161 Atender los tickets de soporte]]
- [[ADR-075 Motor de soporte]]
