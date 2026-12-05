---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-153
criticidad: baja
actores: [Participante, Socio comercial]
normas: [Pedido literal de Pablo (reacciones), Regla 97.4.7 (conceptos codificados)]
---

# CU-153 — Reaccionar a un mensaje

> **Objetivo.** Reaccionar a un mensaje con una reacción de una lista cerrada, una por persona y mensaje.

## Actores y disparador

- **Actor principal:** el cliente o un miembro ADMIN/ATENCIÓN del socio.
- **Disparador:** mantener presionado un mensaje y elegir una reacción.

## Precondiciones

1. La persona participa de la conversación.
2. El mensaje es `VISIBLE`, no está borrado para todos ni purgado y no es `SISTEMA`.

## Flujo principal

1. La persona envía `reaccionarAMensaje` con `reaccion` ∈ {`ME_GUSTA`, `ME_ENCANTA`, `ME_DIVIERTE`, `ME_SORPRENDE`, `ME_ENTRISTECE`, `GRACIAS`}.
2. El sistema inserta o reemplaza la reacción de esa persona (una por mensaje) y emite el evento `REACCION` con nueva versión.
3. `quitarReaccion` la elimina y emite `REACCION` con `reaccion: null`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | El mensaje está borrado para todos, retirado, purgado o es de sistema | 409 `AP-CU153-01` |
| 2b | La conversación está bloqueada | 409 `AP-CU153-02` |
| 1a | Reacción fuera de la lista | 400 de validación del contrato |
| 3a | Quitar una reacción que no existe | 204, sin evento (idempotente) |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- A lo sumo una reacción por persona y mensaje; el otro lado la ve en vivo o al reanudar.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones (`PARTICIPANTE`): `reaccionarAMensaje` (`PUT /conversaciones/{conversacionId}/mensajes/{mensajeId}/reaccion`) y `quitarReaccion` (`DELETE` de la misma ruta).

```ts
export const EntradaCU153 = z.object({
  reaccion: z.enum(['ME_GUSTA', 'ME_ENCANTA', 'ME_DIVIERTE', 'ME_SORPRENDE', 'ME_ENTRISTECE', 'GRACIAS']),
}).strict()

export const ErroresCU153 = {
  MENSAJE_NO_REACCIONABLE: 'AP-CU153-01',
  CONVERSACION_BLOQUEADA: 'AP-CU153-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `MENSAJE_NO_REACCIONABLE` | El mensaje está borrado para todos, retirado, purgado o es de sistema |
| `CONVERSACION_BLOQUEADA` | Uno de los lados bloqueó la conversación |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `TipoDeReaccion` | Lista cerrada, concepto codificado |
| Molécula | `ReaccionRepositorio` | `INSERT … ON CONFLICT (mensaje_chat_id, usuario_id) DO UPDATE` |
| Organismo | `CU153ReaccionarAMensaje` | Reacción + evento en una transacción |
| Página | Selector de reacciones en la burbuja | Accesible por teclado y lector de pantalla |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.evento_publicado` (`REACCION`) | — | `PARTICIPANTE` |

## Interfaz

- **App y portal:** mantener presionado (o botón «Reaccionar» accesible) abre seis reacciones con nombre accesible («Me gusta», «Gracias»…); la elegida queda marcada con forma y texto, no solo con color.

## Restricciones aplicables

Ninguna `R-CHT` propia: la unicidad la da `UNIQUE (mensaje_chat_id, usuario_id)`; la versión del evento cumple `R-CHT-03`.

## Evidencia que deja

`reaccion_chat` · `evento_conversacion`.

## Criterios de aceptación

```gherkin
Dado un mensaje visible del socio
Cuando el cliente reacciona dos veces con reacciones distintas
Entonces queda una sola reacción del cliente con la última elegida

Dado un mensaje borrado para todos
Cuando alguien intenta reaccionar
Entonces recibe 409 AP-CU153-01

Dado un participante sin reacción en un mensaje
Cuando quita la reacción
Entonces recibe 204 y no se emite ningún evento
```

## Ver también

[[CU-150 Iniciar una conversación con un socio]] · [[CU-151 Enviar un mensaje al socio o al cliente]] · [[CU-152 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-154 Organizar la bandeja del socio en carpetas]] · [[CU-155 Bloquear, silenciar y apagar el visto]] · [[CU-156 Borrar un mensaje]] · [[CU-157 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
