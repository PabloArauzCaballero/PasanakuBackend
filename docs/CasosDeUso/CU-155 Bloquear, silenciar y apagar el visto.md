---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-155
criticidad: media
actores: [Participante, Socio comercial]
normas: [Pedido literal de Pablo (bloquear, silenciar, apagar el visto), A3, C3]
---

# CU-155 — Bloquear, silenciar y apagar el visto

> **Objetivo.** Que cada lado bloquee la conversación, la silencie y apague el «visto» por conversación o en todas.

## Actores y disparador

- **Actor principal:** el cliente o un miembro ADMIN/ATENCIÓN del socio.
- **Disparador:** el menú de la conversación o los ajustes de chat.

## Precondiciones

1. La persona participa de la conversación (para las acciones por conversación).

## Flujo principal

1. `bloquearConversacion` marca el bloqueo del lado de la persona (`bloqueada_por_cliente_en` o `bloqueada_por_socio_en`) y emite `CONVERSACION_ACTUALIZADA`; `desbloquearConversacion` lo levanta. Bloquear impide enviar y reaccionar a los dos lados ([[CU-151 Enviar un mensaje al socio o al cliente]]); el historial sigue visible.
2. `cambiarPreferenciasDeConversacion` fija `silencio` ∈ {`OCHO_HORAS`, `UNA_SEMANA`, `SIEMPRE`, `NINGUNO`} y `vistoDesactivado` de la persona en esa conversación.
3. `cambiarPreferenciasDeChat` fija `vistoDesactivadoGlobal`; `verPreferenciasDeChat` lo devuelve.
4. El visto efectivo es recíproco (C3): si cualquiera de los dos lo apagó, nadie emite ni recibe `VISTO`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Bloquear una conversación que ya bloqueó la persona | 200, sin cambio (idempotente) |
| 1b | Desbloquear un bloqueo que puso el otro lado | 409 `AP-CU155-01`: cada lado levanta solo el suyo |
| 2a | Duración de silencio fuera de la lista | 422 `AP-CU155-02` |
| 1c | Un miembro VENTAS intenta bloquear | 404 |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- El bloqueo de un lado no borra nada; silenciar solo suprime el push; el visto apagado se respeta en los dos sentidos.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones (`PARTICIPANTE`): `bloquearConversacion`, `desbloquearConversacion` (`PUT`/`DELETE /conversaciones/{conversacionId}/bloqueo`), `cambiarPreferenciasDeConversacion` (`PUT /conversaciones/{conversacionId}/preferencias`), `verPreferenciasDeChat` y `cambiarPreferenciasDeChat` (`GET`/`PUT /conversaciones/preferencias`).

```ts
export const EntradaCU155 = z.object({
  silencio: z.enum(['NINGUNO', 'OCHO_HORAS', 'UNA_SEMANA', 'SIEMPRE']).optional(),
  vistoDesactivado: z.boolean().optional(),
}).strict()

export const ErroresCU155 = {
  BLOQUEO_DEL_OTRO_LADO: 'AP-CU155-01',
  SILENCIO_INVALIDO: 'AP-CU155-02',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `BLOQUEO_DEL_OTRO_LADO` | Se intenta levantar el bloqueo que puso el otro lado |
| `SILENCIO_INVALIDO` | La duración del silencio no es una de las admitidas |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `VistoEfectivo` | Recíproco: global o por conversación, de cualquiera de los dos lados |
| Molécula | `PreferenciasRepositorio` | Participante y preferencia global con la precondición en la escritura |
| Organismo | `CU155GestionarPrivacidad` | Bloqueo, silencio y visto |
| Página | Menú de la conversación y ajustes de chat | App y portal |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.evento_publicado` (`CONVERSACION_ACTUALIZADA` al bloquear) | — | `PARTICIPANTE` |

## Interfaz

- **App y portal:** menú «Silenciar» con las duraciones, «Bloquear» con confirmación que explica qué pasa, interruptor «Mostrar cuándo leo los mensajes» en la conversación y en Ajustes › Chat, con el texto «Si lo apagás, tampoco vas a ver cuándo leen los tuyos».

## Restricciones aplicables

`R-CHT-04` (el bloqueo no cambia de cliente ni de socio la conversación).

## Evidencia que deja

`conversacion` (bloqueos) · `participante_conversacion` · `preferencia_chat` · `bitacora_evento`.

## Criterios de aceptación

```gherkin
Dado un socio que bloqueó una conversación
Cuando el cliente intenta desbloquearla
Entonces recibe 409 AP-CU155-01 y sigue bloqueada

Dado un cliente con el visto apagado en todas sus conversaciones
Cuando el socio lee sus mensajes
Entonces el cliente no recibe VISTO y el socio tampoco ve cuándo lee el cliente

Dado un participante que pide silenciar por dos días
Cuando envía la preferencia
Entonces recibe 422 AP-CU155-02
```

## Ver también

[[CU-150 Iniciar una conversación con un socio]] · [[CU-151 Enviar un mensaje al socio o al cliente]] · [[CU-152 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-153 Reaccionar a un mensaje]] · [[CU-154 Organizar la bandeja del socio en carpetas]] · [[CU-156 Borrar un mensaje]] · [[CU-157 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
