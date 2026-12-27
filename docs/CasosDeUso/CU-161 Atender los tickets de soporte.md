---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-161
criticidad: media
actores: [Soporte]
normas: [ADR-075, Regla 90.2.7 (rastro de lectura), Regla 96.3.1 (transiciones atómicas)]
---

# CU-161 — Atender los tickets de soporte

> **Objetivo.** Que el equipo de soporte vea qué vence antes, que cada ticket tenga un responsable y que todo lo que se hizo quede escrito.

## Actores y disparador

- **Actor principal:** un operador con `TICKET_ATENDER`.
- **Actor secundario:** el sistema, que cierra los resueltos sin respuesta.
- **Disparador:** un ticket nuevo o una respuesta en la bandeja.

## Precondiciones

1. El operador tiene sesión y el permiso `TICKET_ATENDER`.
2. El ticket no es del propio operador: los suyos no los ve.

## Flujo principal

1. El operador lista la bandeja, ordenada por lo que vence antes, con filtros de estado, prioridad, categoría y asignación.
2. Toma un ticket: pasa a `EN_ATENCION` y queda a su nombre.
3. Responde en el hilo; puede partir de una respuesta guardada del equipo, que se copia al borrador y nunca se envía sola. La primera respuesta cierra ese vencimiento.
4. Anota lo interno en las notas, que la persona no recibe.
5. Si espera algo de la persona, se lo escribe y lo marca `ESPERANDO_PERSONA`: el plazo se pausa.
6. Lo resuelve con un mensaje para la persona, y se cierra cuando ella confirma, cuando lo cierra soporte o al vencer el plazo de cierre automático.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Otro operador lo tomó antes | 409 `AP-CU161-01` |
| 3a | Escribe, cambia el estado o resuelve sin tenerlo asignado | 409 `AP-CU161-02` |
| 5a | El estado actual no admite ese cambio | 409 `AP-CU161-03` |
| 5b | Lo pone a esperar, o lo resuelve, sin haberle escrito a la persona | 422 `AP-CU160-02`, y el plazo sigue corriendo |
| — | Cambia la prioridad | Los vencimientos se corren por la diferencia de plazos; lo pausado y la reapertura se conservan |
| — | Reasigna a quien no está atendiendo, o a la propia persona del ticket | 422 `AP-CU161-04` |
| 3b | Guarda una respuesta con el título de otra activa | 409 `AP-CU161-05` |
| 3c | Guarda una respuesta que otra persona cambió o archivó | 409 `AP-CU161-06`, y queda el cambio del otro |
| 3e | Quiere crear, cambiar o archivar una respuesta guardada sin `RESPUESTA_SOPORTE_EDITAR` | 403 |
| 3d | Ya se llegó al máximo de respuestas activas | 409 `AP-CU161-07` |
| — | El ticket no existe o es del propio operador | 404 |
| — | Sin sesión / sin `TICKET_ATENDER` | 401 / 403 |

## Postcondiciones

- Cada toma, reasignación, cambio de prioridad, de estado, nota y mensaje es una fila del historial con quién y cuándo.
- Cada lectura de la ficha, el hilo, las notas, el historial o un adjunto por un operador queda en `registro_acceso_datos`. Listar la bandeja no (ADR-075 §5).

## Contrato · `openapi/conversaciones.yaml` 0.2.0

`listarBandejaDeSoporte`, `verTicketEnAtencion`, `listarMensajesEnAtencion`, `responderTicket`, `subirAdjuntoEnAtencion`, `verAdjuntoEnAtencion`, `marcarLeidoEnAtencion`, `tomarTicket`, `reasignarTicket`, `cambiarPrioridadDeTicket`, `cambiarEstadoDeTicket`, `listarNotasDeTicket`, `anotarTicket`, `listarHistorialDeTicket`, `listarOperadoresDeSoporte`, `presentarmeComoOperador`, `emitirBoletoDeAtencion`, `listarRespuestasGuardadas`, `guardarRespuesta`, `archivarRespuesta`, `listarVersionesDeRespuesta`.

```ts
export const EntradaCU161 = z.object({
  operadorId: z.string().uuid(),
  motivo: z.string().min(3).max(300),
}).strict()

export const ErroresCU161 = {
  TICKET_YA_TOMADO: 'AP-CU161-01',
  TICKET_DE_OTRO_OPERADOR: 'AP-CU161-02',
  TRANSICION_NO_ADMITIDA: 'AP-CU161-03',
  OPERADOR_NO_DISPONIBLE: 'AP-CU161-04',
  TITULO_REPETIDO: 'AP-CU161-05',
  RESPUESTA_CAMBIADA: 'AP-CU161-06',
  DEMASIADAS_RESPUESTAS: 'AP-CU161-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `TICKET_YA_TOMADO` | Otro operador lo tomó antes |
| `TICKET_DE_OTRO_OPERADOR` | Lo atiende otra persona |
| `TRANSICION_NO_ADMITIDA` | El estado actual no admite ese cambio |
| `OPERADOR_NO_DISPONIBLE` | No usó la bandeja hace poco, o es la persona del ticket |
| `TITULO_REPETIDO` | Otra respuesta guardada activa ya se llama así |
| `RESPUESTA_CAMBIADA` | Otra persona la cambió o la archivó mientras se editaba |
| `DEMASIADAS_RESPUESTAS` | Se llegó al máximo de respuestas guardadas activas |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `EstadoDeTicket` | Qué transición admite cada estado; puro |
| Molécula | `TicketRepositorio` · `OperadorRepositorio` · `RastroDeLecturas` | Bandeja, `UPDATE` condicionado, operadores activos, rastro |
| Organismo | `CU161Bandeja` · `CU161Atender` | Leer; tomar, reasignar, anotar y resolver |
| Página | `RutasDeAtencion` · pantallas `rutas/soporte` del backoffice | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.ticket_actualizado` · `conversaciones.ticket_respondido` · `conversaciones.ticket_vencido` | `TrabajoDeSoporte` | `TICKET_ATENDER` · `RESPUESTA_SOPORTE_EDITAR` para cambiar las respuestas guardadas |

## Interfaz

- **App:** la persona ve el estado y las respuestas; nunca las notas ni quién la atiende.
- **Backoffice:** Soporte › Bandeja, y la ficha con el hilo, las notas, el historial, las acciones y la encuesta. Soporte › Respuestas guardadas: las ve todo el equipo; la jefatura las crea, las cambia y ve quién cambió qué.

## Restricciones aplicables

`R-TKT-02` · `R-TKT-04` · `R-TKT-07`

## Evidencia que deja

`ticket_atencion` · `nota_ticket` · `evento_ticket` · `respuesta_guardada` · `version_respuesta_guardada` · `registro_acceso_datos`

## Criterios de aceptación

```gherkin
Dado un ticket sin asignar
Cuando dos operadores lo toman a la vez
Entonces uno lo atiende y el otro recibe 409 AP-CU161-01

Dada una nota interna en un ticket
Cuando la persona lista sus tickets, el ticket y sus mensajes
Entonces la nota no aparece ni cambia nada de lo que ve

Dado un operador que abrió un ticket como participante
Cuando busca ese ticket en la bandeja o lo abre
Entonces no aparece y recibe 404

Dado un operador sin el ticket asignado
Cuando responde
Entonces recibe 409 AP-CU161-02

Dado un ticket tomado al que nadie le respondió
Cuando el operador lo pone a esperar sin escribirle
Entonces recibe 422 AP-CU160-02 y el vencimiento sigue corriendo

Dado un operador que ya respondió
Cuando la persona vuelve a escribir
Entonces para ponerlo a esperar tiene que contestarle de nuevo

Dado un ticket que estuvo en pausa
Cuando cambia la prioridad para arriba o para abajo
Entonces el tiempo de la pausa se conserva

Dado un ticket reabierto
Cuando cambia la prioridad
Entonces el plazo cuenta desde la reapertura y no nace vencido

Dado un ticket sin responder
Cuando sube la prioridad
Entonces se adelantan los dos vencimientos y no se regala lo ya consumido

Dado un ticket que pasó su plazo
Cuando corre el control de vencidos
Entonces el equipo recibe un solo aviso por ese vencimiento

Dado un ticket que nadie tomó
Cuando pasa su plazo y ya corrió el control de vencidos
Entonces la bandeja lo muestra vencido

Dado un ticket atendido
Cuando soporte escribe y cuando escribe la persona
Entonces solo lo de soporte le avisa a la persona, sin el texto

Dada una respuesta guardada por un operador
Cuando otro la cambia y el primero guarda la versión vieja
Entonces el primero recibe 409 AP-CU161-06 y queda el cambio del segundo

Dada una respuesta guardada que se cambió y se archivó
Cuando la jefatura pide sus versiones
Entonces ve cada texto con quien lo escribió, y ningún reintento agrega otra

Dado tickets resueltos, reabiertos, cerrados y sin responder en un mes
Cuando se calculan los tickets abiertos de ese mes
Entonces cuenta los que al cierre seguían sin resolver según su historial

Dado tickets con y sin respuesta de un operador
Cuando se calcula el tiempo de primera respuesta del mes
Entonces promedia solo los respondidos en el mes y dice cuántas personas hay detrás

Dado un ticket resuelto desde el que se pidió un reembolso
Cuando llega el aviso de que se rechazó
Entonces queda una nota, vuelve a quien lo atendía y la persona no recibe mensaje

Dado un ticket cerrado desde el que se pidió un reembolso
Cuando llega el aviso de que se rechazó
Entonces solo se le agrega la nota y sigue cerrado
```

## Ver también

[[ADR-075 Motor de soporte]] · [[CU-160 Pedir ayuda y conversar con soporte]] · [[CU-158 Denunciar un mensaje y moderarlo]]
- [[CU-162 Resolver el reclamo de entrega de un negocio]]
