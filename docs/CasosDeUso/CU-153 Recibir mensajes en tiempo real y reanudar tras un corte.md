---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-153
criticidad: alta
actores: [Participante, Socio comercial, Sistema]
normas: [D9 de Pablo, A3, ADR-071, Regla 90.2.2 (sin token en la URL), Regla 98.4 (consistencia eventual visible)]
---

# CU-153 — Recibir mensajes en tiempo real y reanudar tras un corte

> **Objetivo.** Que los mensajes, reacciones, borrados, entregas y vistos lleguen al instante y, si la red se corta, se recuperen sin perder ni duplicar nada; y que «entregado» y «visto» respeten el visto apagado.

## Actores y disparador

- **Actor principal:** el dispositivo de un participante (app o portal).
- **Actor secundario:** el relevo del outbox y la réplica del servicio que tiene el socket.
- **Disparador:** abrir la app o el portal, recuperar la red, o leer una conversación.

## Precondiciones

1. La persona tiene sesión vigente.
2. Pidió un boleto con `emitirBoletoDeTiempoReal` hace menos de 60 s.

## Flujo principal

1. El cliente pide un boleto (`POST /conversaciones/tiempo-real/boletos`) y abre el WebSocket `/conversaciones/tiempo-real` con el subprotocolo `aportaya.chat.v1`.
2. Su primer marco es `autenticar` con el boleto y `reanudar` (la última `version` aplicada por cada conversación abierta). El sistema consume el boleto con la precondición en la escritura y responde `listo`.
3. El sistema reenvía, en orden, los eventos que faltan desde `evento_conversacion` y pasa a vivo: cada cambio guardado viaja por el outbox a Kafka y cada réplica lo entrega a sus sockets de esa conversación.
4. El cliente aplica cada `evento` solo si su versión es la siguiente; si detecta un hueco lo pide por REST (`listarEventosDeConversacion`).
5. Al mostrar mensajes, el cliente envía `leido` (o `marcarLectura` por REST). El sistema avanza las posiciones de entrega y lectura (nunca retroceden) y emite `ENTREGADO`; emite `VISTO` al otro lado solo si ninguno de los dos apagó el visto (global o en esa conversación).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Boleto inexistente, vencido, ya usado o de una sesión revocada | Cierre 4401 (`AP-CU153-01`); el cliente pide otro boleto |
| 2b | No llega `autenticar` en 5 s | Cierre 4408 |
| 3a | La versión pedida es anterior al feed conservado (30 días) o faltan más de 500 eventos | Marco `resincronizar` / 409 `AP-CU153-02`; el cliente recarga por REST |
| 5a | `hastaSecuencia` mayor que la última secuencia de la conversación | 422 `AP-CU153-03` |
| 2c | `reanudar` con más de 200 conversaciones | 422 `AP-CU153-04` en el marco `error` |
| 3b | Kafka no responde | Los mensajes se guardan igual; el vivo se retrasa y la reanudación por versión completa al volver |
| 3c | El socket se corta a mitad de una ráfaga | Al reconectar, `reanudar` trae lo que falta: 0 perdidos, 0 duplicados |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- Cada dispositivo aplicó cada cambio una sola vez y en orden de versión.
- Ningún boleto ni JWT quedó en una URL ni en un log.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones REST (`PARTICIPANTE`): `emitirBoletoDeTiempoReal` (`POST /conversaciones/tiempo-real/boletos`), `listarEventosDeConversacion` (`GET /conversaciones/{conversacionId}/eventos`) y `marcarLectura` (`POST /conversaciones/{conversacionId}/lectura`). El socket `GET /conversaciones/tiempo-real` y sus marcos están en `servicios/conversaciones/src/main/resources/protocolo/tiempo-real-v1.md` (ADR-071).

```ts
export const EntradaCU153 = z.object({
  tipo: z.literal('autenticar'),
  boleto: z.string().min(43).max(64),
  reanudar: z.array(z.object({ conversacionId: z.string().uuid(), version: z.number().int().min(0) }).strict()).max(200),
}).strict()

export const ErroresCU153 = {
  BOLETO_INVALIDO: 'AP-CU153-01',
  VERSION_FUERA_DEL_FEED: 'AP-CU153-02',
  LECTURA_FUERA_DE_RANGO: 'AP-CU153-03',
  DEMASIADAS_CONVERSACIONES: 'AP-CU153-04',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `BOLETO_INVALIDO` | Boleto inexistente, vencido, ya usado o de una sesión revocada (cierre 4401) |
| `VERSION_FUERA_DEL_FEED` | La versión pedida ya no está en el feed conservado o faltan demasiados eventos |
| `LECTURA_FUERA_DE_RANGO` | Se marca leído más allá de la última secuencia |
| `DEMASIADAS_CONVERSACIONES` | Se pide reanudar más de 200 conversaciones en un marco |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `Boleto` | 256 bits aleatorios; se guarda su SHA-256; un uso, 60 s |
| Átomo | `MarcoDelProtocolo` | Lee y valida cada marco con lista blanca de campos; ≤ 64 KB |
| Molécula | `FeedDeConversacion` | Eventos desde una versión, en orden, con tope |
| Molécula | `DifusorPorKafka` | Consume con grupo por réplica y entrega a los sockets suscritos |
| Organismo | `ManejadorDeTiempoReal` | Autentica, reanuda, recibe `enviar`/`leido` y difunde |
| Página | Autómata de conexión en `apps/movil` y `apps/portal-socios` | Backoff con jitter, reanudación y dedupe |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.evento_publicado` (clave `conversacionId`) | Trabajo que vence boletos y recorta el feed a los 30 días (por partición, nunca `DELETE` por fila) | `PARTICIPANTE` |

## Interfaz

- **App y portal:** indicador discreto «Conectando…» solo si el corte dura más de 3 s; los mensajes en camino muestran «enviando»; doble tilde para entregado y tilde de color **con texto** «Visto» para leído (sin depender solo del color). Con el visto apagado no se muestra «Visto» en ninguna dirección.

## Restricciones aplicables

`R-CHT-03` (feed append-only, versión única) · `R-CHT-04` (contadores y lecturas no retroceden) · `R-CHT-07` (boleto de
un uso: no se re-arma ni vuelve a estar disponible, y vence a más tardar 5 minutos después de emitido).

## Evidencia que deja

`boleto_tiempo_real` · `evento_conversacion` · `participante_conversacion` · métricas de conexiones y latencia.

## Criterios de aceptación

```gherkin
Dado un dispositivo conectado con un boleto válido
Cuando usa el mismo boleto para abrir otra conexión
Entonces la segunda conexión se cierra con 4401

Dado un cliente que aplicó hasta la versión 40 de una conversación
Cuando reconecta pidiendo reanudar desde la versión 40 y la conversación va por la 45
Entonces recibe las versiones 41 a 45 en orden y ninguna repetida

Dado un socio que apagó el visto en una conversación
Cuando lee los mensajes del cliente
Entonces el cliente recibe ENTREGADO y no recibe VISTO

Dado un participante que marca leído más allá de la última secuencia
Cuando envía la lectura
Entonces recibe 422 AP-CU153-03
```

## Ver también

[[CU-151 Iniciar una conversación con un socio]] · [[CU-152 Enviar un mensaje al socio o al cliente]] · [[CU-154 Reaccionar a un mensaje]] · [[CU-155 Organizar la bandeja del socio en carpetas]] · [[CU-156 Bloquear, silenciar y apagar el visto]] · [[CU-157 Borrar un mensaje]] · [[CU-158 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
