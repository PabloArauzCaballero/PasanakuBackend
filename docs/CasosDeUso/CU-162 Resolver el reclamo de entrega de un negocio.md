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

- **Actor principal:** un operador con `TICKET_ATENDER`.
- **Actores secundarios:** el cliente de la compra y el negocio que reclama (desde su portal, en `publicidad`).
- **Disparador:** `publicidad.reclamo_de_entrega_abierto`, que sale solo cuando el núcleo ya congeló la retención.

## Precondiciones

1. La compra sigue retenida: el vencimiento de los 7 días no corre mientras el reclamo esté abierto.
2. Quien resuelve no es el cliente, ni quien abrió el reclamo, ni alguien de ese negocio.

## Flujo principal

1. Llega el reclamo. El servicio abre un ticket a nombre del cliente, con lo que dijo el negocio, y le avisa.
2. El cliente tiene 3 días hábiles para contestar. La fecha la fija `publicidad` (`responderHasta`), para que todas las pantallas digan la misma, y es el vencimiento del ticket.
3. El cliente contesta en el hilo, o desde su compra (`publicidad.reclamo_de_entrega_respondido`, que entra al hilo como un mensaje suyo): el reclamo pasa a `EN_REVISION` y corre el plazo normal de soporte.
4. Un operador toma el ticket, conversa y resuelve `NEGOCIO` o `CLIENTE` con un motivo que el cliente lee en el hilo.
5. Sale `conversaciones.reclamo_de_entrega_resuelto`. `publicidad` se lo pide al núcleo: pagar al negocio o liberar al cliente.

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
| — | El cliente muestra el código con el reclamo abierto | `publicidad.reclamo_de_entrega_cerrado`: se cierra sin resolución |

## Postcondiciones

- La resolución, su motivo, quién y cuándo quedan escritos una sola vez.
- Este servicio no mueve dinero ni conoce el saldo de nadie.

## Contrato · `openapi/conversaciones.yaml` 0.3.0

`resolverReclamoDeEntrega`. El reclamo viaja además dentro del ticket, del lado de la persona y del operador.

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
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CLIENTE_EN_PLAZO` | A favor del negocio antes de que el cliente conteste o venza su plazo |
| `RECLAMO_YA_TERMINADO` | Ya tiene otra resolución, o se cerró porque la entrega se confirmó |
| `RESUELVE_UNA_PARTE` | Quien resuelve pertenece al negocio que reclama |
| `RECLAMO_SIN_RESOLVER` | Se intenta resolver o cerrar el ticket antes que el reclamo |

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
| `conversaciones.reclamo_de_entrega_resuelto` · `conversaciones.ticket_respondido` | `publicidad.reclamo_de_entrega_abierto` · `publicidad.reclamo_de_entrega_respondido` · `publicidad.reclamo_de_entrega_cerrado` | `TICKET_ATENDER` |

## Interfaz

- **App:** el hilo explica qué dice el negocio, hasta cuándo se puede contestar y que la compra no se puede cancelar mientras tanto.
- **Backoffice:** la ficha del ticket muestra el importe, lo que dijo el negocio, el plazo y las dos salidas.

## Restricciones aplicables

`R-TKT-04` · `R-TKT-05`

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

Dado un reclamo en revisión
Cuando dos pedidos lo resuelven distinto a la vez
Entonces vale uno solo y sale un solo evento

Dado un reclamo de entrega abierto
Cuando el cliente o el operador intentan cerrar el ticket
Entonces reciben 409 AP-CU162-04

Dado un operador que también atiende ese negocio
Cuando resuelve el reclamo
Entonces recibe 409 AP-CU162-03

Dado un reclamo abierto
Cuando el cliente muestra el código y la entrega se confirma
Entonces el reclamo y el ticket se cierran sin resolución
```

## Ver también

- [[CU-160 Pedir ayuda y conversar con soporte]] · [[CU-161 Atender los tickets de soporte]]
- [[ADR-075 Motor de soporte]]
