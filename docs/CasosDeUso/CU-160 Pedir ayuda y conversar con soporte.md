---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-160
criticidad: media
actores: [Participante]
normas: [ADR-075, Regla 90.1.3 (autorización por objeto), Regla 96.3.3 (idempotencia)]
---

# CU-160 — Pedir ayuda y conversar con soporte

> **Objetivo.** Que una persona cuente un problema desde la app, lo siga en vivo con un operador y sepa siempre en qué estado está.

## Actores y disparador

- **Actor principal:** el participante con sesión.
- **Disparadores:** «Hablar con soporte» en Ayuda, o «Pedir ayuda» en un movimiento.

## Precondiciones

1. La persona tiene sesión con rol `PARTICIPANTE`.

## Flujo principal

1. La persona elige una categoría, escribe un asunto y cuenta qué pasó (`abrirTicket`). Si viene de un movimiento, viaja su referencia, y se le pregunta a su servicio dueño si es de esa persona; si no contesta en un segundo, el ticket se abre igual, sin verificar.
2. El sistema crea el ticket `ABIERTO` con un código `SOP-XXXXXXXX`, la prioridad que corresponde a la categoría y los vencimientos en horario de atención. El primer mensaje es lo que contó.
3. La persona ve «Mis tickets» y abre el hilo. Cada novedad llega como aviso y la app pide lo nuevo.
4. Responde con texto o una foto. Si el ticket esperaba su respuesta, vuelve a `EN_ATENCION`.
5. Cuando soporte lo da por `RESUELTO`, la persona puede cerrarlo, o escribir y así reabrirlo.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Ya tiene el máximo de tickets sin cerrar | 409 `AP-CU160-01` |
| 1b | El mismo `idCliente` otra vez | 200 con el mismo ticket |
| 4a | Mensaje sin texto y sin foto | 422 `AP-CU160-02` |
| 4b | El ticket está cerrado | 409 `AP-CU160-03` |
| 4c | Demasiados mensajes por minuto | 429 `AP-CU160-04` |
| 4d | El archivo no es una foto admitida | 422 `AP-CU160-05` |
| 4e | El adjunto ya se usó o es de otra persona | 409 `AP-CU160-06` |
| 4f | El almacén no responde | 503 `AP-CU160-07` |
| 4g | Ese `idCliente` ya se usó en otro ticket | 422 `AP-CU160-08` |
| 1c | Con la cuenta suspendida, ya abrió el máximo de casos en 24 horas (3, valor de prueba) | 429 `AP-CU160-09` con `Retry-After`; contestar los que ya tiene no cuenta |
| 1d | Con la cuenta suspendida, quiere subir una foto, cerrar el caso o usar otra función; o el interruptor está apagado | 403 `AP-SEG-02` |
| 6a | Ya calificó y manda otra cosa | 409 `AP-CU160-10`; repetir la misma devuelve la que quedó |
| 6b | Quiere calificar un ticket abierto, o que nadie contestó | 409 `AP-CU160-11` |
| — | El ticket es de otra persona o no existe | 404, sin contar por qué |
| — | Sin sesión / sin rol de participante | 401 / 403 |

## Con la cuenta suspendida

- Hoy **no** se puede: la decisión A-4 de CU-134 (Pablo, 2026-11-26) deja bloqueado reclamar con la cuenta suspendida. `CUENTA_SUSPENDIDA_PIDE_SOPORTE` está apagado en todos los entornos.
- Si se decide encenderlo, la sesión restringida alcanza para pedir, leer y contestar los casos propios.
- Quien atiende ve que la cuenta está suspendida, nunca por qué, y tiene un texto listo que no habla del motivo. El aviso es el mismo para toda suspensión: distinguir la de seguridad o cumplimiento ya sería contarlo.

## Postcondiciones

- El ticket, sus mensajes y su historial quedan guardados y no se editan.

## Contrato · `openapi/conversaciones.yaml` 0.3.0

`abrirTicket`, `listarMisTickets`, `verMiTicket`, `listarMensajesDeMiTicket`, `escribirEnMiTicket`, `subirAdjuntoAMiTicket`, `verAdjuntoDeMiTicket`, `marcarLeidoMiTicket`, `cerrarMiTicket`, `calificarMiTicket`, `consultarAtencion`, `emitirBoletoDeSoporte`.

```ts
export const EntradaCU160 = z.object({
  idCliente: z.string().uuid(),
  categoria: z.enum(['ACCESO', 'SEGURIDAD', 'PAGOS', 'GRUPO', 'BILLETERA', 'TIENDA', 'CUENTA', 'OTRO']),
  asunto: z.string().min(3).max(120),
  descripcion: z.string().min(1).max(4000),
}).strict()

export const ErroresCU160 = {
  DEMASIADOS_TICKETS_ABIERTOS: 'AP-CU160-01',
  MENSAJE_VACIO: 'AP-CU160-02',
  TICKET_CERRADO: 'AP-CU160-03',
  LIMITE_DE_ENVIO: 'AP-CU160-04',
  ADJUNTO_NO_ADMITIDO: 'AP-CU160-05',
  ADJUNTO_NO_DISPONIBLE: 'AP-CU160-06',
  ALMACEN_NO_DISPONIBLE: 'AP-CU160-07',
  ID_CLIENTE_YA_USADO: 'AP-CU160-08',
  CASOS_DEL_DIA: 'AP-CU160-09',
  ATENCION_YA_CALIFICADA: 'AP-CU160-10',
  ATENCION_NO_CALIFICABLE: 'AP-CU160-11',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `DEMASIADOS_TICKETS_ABIERTOS` | Llegó al máximo de tickets sin cerrar |
| `MENSAJE_VACIO` | Sin texto ni adjunto |
| `TICKET_CERRADO` | El ticket ya terminó |
| `LIMITE_DE_ENVIO` | Demasiados envíos por minuto |
| `ADJUNTO_NO_ADMITIDO` | No es una foto admitida o pesa demasiado |
| `ADJUNTO_NO_DISPONIBLE` | Ya se usó o es de otra persona |
| `ALMACEN_NO_DISPONIBLE` | El almacén de archivos no respondió |
| `ID_CLIENTE_YA_USADO` | El identificador ya nombra otro mensaje |
| `CASOS_DEL_DIA` | Con la cuenta suspendida, llegó al máximo de casos en 24 horas |
| `ATENCION_YA_CALIFICADA` | El ticket ya tiene otra calificación |
| `ATENCION_NO_CALIFICABLE` | Sigue abierto, o nadie de soporte contestó |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `HorarioDeAtencion` | Suma y mide tiempo de atención; puro |
| Molécula | `TicketRepositorio` · `HiloDelTicketRepositorio` | El ticket con su precondición; mensajes y adjuntos |
| Molécula | `SoporteConCuentaSuspendida` | El tope del día y la marca para quien atiende |
| Organismo | `CU160PedirAyuda` · `CU160Conversar` | Abrir, listar y cerrar; escribir y leer |
| Página | `RutasDeSoporte` | Traduce y delega |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.ticket_actualizado` (solo identificadores) | `TrabajoDeSoporte` cierra los resueltos sin respuesta | `PARTICIPANTE` |

## Interfaz

- **App:** Ayuda explica la diferencia entre hablar con soporte y presentar un reclamo. «Mis tickets», formulario e hilo. Al cerrarse, una encuesta opcional: de una a cinco estrellas y un comentario.
- **Backoffice:** ver [[CU-161 Atender los tickets de soporte]].

## Restricciones aplicables

`R-TKT-01` · `R-TKT-03` · `R-TKT-06`

## Evidencia que deja

`ticket_atencion` · `mensaje_ticket` · `adjunto_ticket` · `evento_ticket` · `encuesta_ticket`

## Criterios de aceptación

```gherkin
Dado un participante que pidió ayuda
Cuando la app reintenta con el mismo idCliente
Entonces hay un solo ticket y un solo primer mensaje

Dado el ticket de una persona
Cuando otra persona pide el ticket, sus mensajes o su adjunto
Entonces recibe 404

Dado un ticket que espera la respuesta de la persona
Cuando la persona escribe
Entonces vuelve a EN_ATENCION y el vencimiento se corre lo que duró la espera

Dado un ticket cerrado
Cuando la persona escribe
Entonces recibe 409 AP-CU160-03

Dada una persona con la cuenta suspendida que ya abrió el máximo de casos del día
Cuando abre otro
Entonces recibe 429 AP-CU160-09 y puede seguir contestando los que tiene

Dada una persona que escribe en su caso con la cuenta suspendida
Cuando un operador abre ese caso
Entonces ve que la cuenta está suspendida y la persona no recibe esa marca

Dado un ticket abierto desde un movimiento
Cuando su servicio dueño no confirma que es de la persona
Entonces se abre igual y el operador lo ve sin verificar

Dado un ticket atendido y cerrado
Cuando la persona lo califica dos veces igual
Entonces queda una sola calificación y soporte la ve en la ficha

Dado un ticket abierto, o que nadie contestó
Cuando la persona lo califica
Entonces recibe 409 AP-CU160-11
```

## Ver también

[[ADR-075 Motor de soporte]] · [[CU-161 Atender los tickets de soporte]] · [[CU-52 Atender un reclamo en plazo]]
- [[CU-162 Resolver el reclamo de entrega de un negocio]]
