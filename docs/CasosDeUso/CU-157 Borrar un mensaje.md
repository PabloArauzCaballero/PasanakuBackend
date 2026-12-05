---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-157
criticidad: media
actores: [Participante, Socio comercial, Sistema]
normas: [D16 de Pablo (borrar para mí siempre, para todos hasta 1 h, retención 2 años; plazos a confirmar con legal)]
---

# CU-157 — Borrar un mensaje

> **Objetivo.** Borrar un mensaje para uno mismo siempre, o para todos dentro de la primera hora, conservando el contenido como evidencia hasta que vence la retención.

## Actores y disparador

- **Actor principal:** el cliente o un miembro ADMIN/ATENCIÓN del socio.
- **Actor secundario:** el trabajo de retención.
- **Disparador:** «Borrar» en el menú del mensaje.

## Precondiciones

1. La persona participa de la conversación.
2. Para «para todos»: es el autor y no pasó la ventana configurada (1 h).

## Flujo principal

1. La persona envía `borrarMensaje` con `alcance` ∈ {`PARA_MI`, `PARA_TODOS`}.
2. `PARA_MI`: inserta `mensaje_oculto` (idempotente); no emite eventos al otro lado.
3. `PARA_TODOS`: `UPDATE … SET borrado_para_todos_en = now() WHERE id = :m AND autor_id = :actor AND borrado_para_todos_en IS NULL AND enviado_en > now() - :ventana` (la precondición en la escritura) y emite `MENSAJE_BORRADO`; los dos lados ven «Mensaje eliminado». El contenido se conserva para disputas.
4. El trabajo de retención vacía el contenido de los mensajes con `retener_hasta` vencido (`contenido_purgado_en`) y da de baja sus adjuntos en MinIO; la fila queda.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 3a | Pasó la ventana de borrado para todos | 409 `AP-CU157-01` |
| 3b | Quien borra para todos no es el autor | 422 `AP-CU157-02` |
| 3c | Ya estaba borrado para todos | 200, sin evento nuevo (idempotente) |
| 2a | Borrar para mí dos veces | 200, sin fila nueva |
| 3d | El mensaje está en revisión por una denuncia | 409 `AP-CU157-03`: no se borra para todos mientras se modera |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- Para mí: solo esa persona deja de verlo. Para todos: nadie lo ve en el chat, y el contenido sigue disponible para un moderador o una disputa hasta la retención.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operación (`PARTICIPANTE`): `borrarMensaje` (`POST /conversaciones/{conversacionId}/mensajes/{mensajeId}/borrado`).

```ts
export const EntradaCU157 = z.object({
  alcance: z.enum(['PARA_MI', 'PARA_TODOS']),
}).strict()

export const ErroresCU157 = {
  FUERA_DE_LA_VENTANA: 'AP-CU157-01',
  SOLO_EL_AUTOR: 'AP-CU157-02',
  MENSAJE_EN_REVISION: 'AP-CU157-03',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `FUERA_DE_LA_VENTANA` | Pasó el plazo para borrar para todos (1 h, configurable) |
| `SOLO_EL_AUTOR` | Borrar para todos lo puede hacer solo quien escribió el mensaje |
| `MENSAJE_EN_REVISION` | El mensaje tiene una denuncia abierta |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `VentanaDeBorrado` | Plazo configurable con reloj inyectado |
| Molécula | `BorradoRepositorio` | Oculto idempotente y borrado para todos con precondición |
| Organismo | `CU157BorrarMensaje` | Borra y emite el evento en una transacción |
| Organismo | `TrabajoDeRetencion` | Purga contenido vencido por lotes, ShedLock, idempotente |
| Página | Menú del mensaje | «Borrar para mí» y, si aplica, «Borrar para todos» |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.evento_publicado` (`MENSAJE_BORRADO`) | `TrabajoDeRetencion` diario (ShedLock) | `PARTICIPANTE` |

## Interfaz

- **App y portal:** «Borrar para todos» solo aparece en mensajes propios dentro del plazo, con el tiempo restante; la burbuja borrada muestra «Mensaje eliminado» en cursiva con ícono, sin depender del color.

## Restricciones aplicables

`R-CHT-01` (el borrado para todos y la purga ocurren una sola vez y no editan el contenido).

## Evidencia que deja

`mensaje_oculto` · `mensaje_chat.borrado_para_todos_en` · `mensaje_chat.contenido_purgado_en` · `evento_conversacion`.

## Criterios de aceptación

```gherkin
Dado un mensaje del cliente enviado hace 61 minutos
Cuando el cliente lo borra para todos
Entonces recibe 409 AP-CU157-01 y el mensaje sigue visible

Dado un mensaje del socio
Cuando el cliente lo borra para todos
Entonces recibe 422 AP-CU157-02

Dado un mensaje del cliente enviado hace 10 minutos
Cuando el cliente lo borra para todos dos veces
Entonces el socio ve Mensaje eliminado y se emitió un solo evento MENSAJE_BORRADO

Dado un mensaje con la retención vencida
Cuando corre el trabajo de retención
Entonces el mensaje queda sin contenido y su fila se conserva
```

## Ver también

[[CU-151 Iniciar una conversación con un socio]] · [[CU-152 Enviar un mensaje al socio o al cliente]] · [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-154 Reaccionar a un mensaje]] · [[CU-155 Organizar la bandeja del socio en carpetas]] · [[CU-156 Bloquear, silenciar y apagar el visto]] · [[CU-158 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
