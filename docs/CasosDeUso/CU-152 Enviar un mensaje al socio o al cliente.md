---
tags:
  - caso-uso
  - modulo/17-conversaciones
codigo: CU-152
criticidad: alta
actores: [Participante, Socio comercial]
normas: [D10, D16 de Pablo, ADR-034 (archivos), ADR-071 (idempotencia), Regla 90.1.6 (uploads), Regla 90.1.14 (rate limit)]
---

# CU-152 — Enviar un mensaje al socio o al cliente

> **Objetivo.** Que cliente y socio se manden texto, fotos, instantáneas, audios y ubicaciones en orden, sin duplicar un mensaje cuando el celular reintenta y sin aceptar un archivo que no es lo que dice ser.

## Actores y disparador

- **Actor principal:** el cliente de la conversación o un miembro `ADMIN`/`ATENCION` del socio.
- **Disparador:** «Enviar» en la conversación (app o portal), por REST o por el marco `enviar` del socket ([[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]]).

## Precondiciones

1. La conversación es de la persona (cliente o miembro que atiende).
2. No está bloqueada por ninguno de los dos lados.
3. Para un adjunto: se subió antes con `subirAdjunto` y está `PENDIENTE`.

## Flujo principal

1. Para imagen, instantánea o audio, la app sube el archivo con `subirAdjunto` (multipart). El sistema decide el tipo por los primeros bytes, valida tamaño y duración por ámbito `CHAT`, calcula el SHA-256, lo guarda en MinIO con una clave opaca y devuelve `adjuntoId` `PENDIENTE`.
2. La app envía `enviarMensaje` con `idCliente` (UUID generado antes del primer intento), `tipo` y su contenido: `texto`, `adjuntoId` (+ `texto` opcional como pie) o `ubicacion` (`latitud`, `longitud` con 5 decimales como cadena, `etiqueta` opcional).
3. Con la conversación bloqueada (`FOR UPDATE`), el sistema busca `(autor, idCliente)`: si existe, devuelve ese mensaje (200). Si no, incrementa `ultima_secuencia` y `ultima_version`, inserta el `mensaje_chat`, ata el adjunto, inserta el `evento_conversacion` `MENSAJE_NUEVO` y el outbox, todo en una transacción (201).
4. `listarMensajes` pagina por secuencia (`antesDeSecuencia` / `despuesDeSecuencia`), oculta los borrados para la persona y devuelve los borrados para todos como «Mensaje eliminado».
5. `verContenidoDeAdjunto` entrega la foto o el audio, solo a los participantes, y deja rastro de lectura. `verAdjunto` (URL temporal de 5 minutos, solo sirve dentro de la red interna) convive hasta que los clientes la dejen.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | La conversación está bloqueada por cualquiera de los lados | 409 `AP-CU152-01` |
| 2b | El contenido no coincide con el tipo (texto vacío, ubicación fuera de rango, adjunto en un TEXTO) | 422 `AP-CU152-02` |
| 1a | El archivo no es imagen JPEG/PNG/WebP ni audio M4A (iPhone o Android)/AAC/Ogg-Opus por su contenido, o supera tamaño o duración | 422 `AP-CU152-03` |
| 3a | El mismo `idCliente` ya identifica un mensaje de la persona en otra conversación | 422 `AP-CU152-04` |
| 3b | Superó 30 mensajes o 10 adjuntos por minuto | 429 `AP-CU152-05` con `Retry-After` |
| 2c | El adjunto no existe, ya está atado, es de otra conversación o lo subió otra persona | 409 `AP-CU152-06` |
| 1b | MinIO no responde | 503 `AP-CU152-07`; el mensaje no se envía sin su adjunto |
| 3c | Reintento con el mismo `idCliente` y la misma conversación | 200 con el mismo `mensajeId` y `secuencia` |
| — | La conversación no existe o la persona no es su cliente ni un miembro ADMIN/ATENCIÓN del socio | 404, sin contar por qué (BOLA) |
| — | Sin sesión / con un rol que no es participante | 401 / 403 |

## Postcondiciones

- El mensaje tiene una secuencia única y consecutiva en su conversación; su contenido no se edita nunca (R-CHT-01).
- El otro lado lo recibe en vivo o al reanudar, y un push si tiene la app cerrada y no la silenció.

## Contrato · `openapi/conversaciones.yaml` 0.1.0

Operaciones (todas `PARTICIPANTE`): `enviarMensaje` (`POST /conversaciones/{conversacionId}/mensajes`), `listarMensajes` (`GET …/mensajes`), `subirAdjunto` (`POST …/adjuntos`, multipart) y `verAdjunto`, `verContenidoDeAdjunto` (`GET …/adjuntos/{adjuntoId}`).

```ts
export const EntradaCU152 = z.discriminatedUnion('tipo', [
  z.object({ tipo: z.literal('TEXTO'), idCliente: z.string().uuid(), texto: z.string().min(1).max(4000) }).strict(),
  z.object({ tipo: z.enum(['IMAGEN', 'INSTANTANEA', 'AUDIO']), idCliente: z.string().uuid(), adjuntoId: z.string().uuid(), texto: z.string().max(1000).optional() }).strict(),
  z.object({ tipo: z.literal('UBICACION'), idCliente: z.string().uuid(), ubicacion: z.object({ latitud: z.string().regex(/^-?\d{1,2}\.\d{1,5}$/), longitud: z.string().regex(/^-?\d{1,3}\.\d{1,5}$/), etiqueta: z.string().max(200).optional() }).strict() }).strict(),
])

export const ErroresCU152 = {
  CONVERSACION_BLOQUEADA: 'AP-CU152-01',
  CONTENIDO_INCOHERENTE: 'AP-CU152-02',
  ADJUNTO_NO_ADMITIDO: 'AP-CU152-03',
  ID_CLIENTE_DE_OTRO_MENSAJE: 'AP-CU152-04',
  LIMITE_DE_ENVIO: 'AP-CU152-05',
  ADJUNTO_NO_DISPONIBLE: 'AP-CU152-06',
  ALMACEN_NO_DISPONIBLE: 'AP-CU152-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CONVERSACION_BLOQUEADA` | Uno de los dos lados bloqueó la conversación |
| `CONTENIDO_INCOHERENTE` | El contenido no coincide con el tipo o está fuera de rango (R-CHT-02) |
| `ADJUNTO_NO_ADMITIDO` | Tipo real, tamaño o duración fuera de lo admitido para el ámbito CHAT |
| `ID_CLIENTE_DE_OTRO_MENSAJE` | El idCliente ya identifica un mensaje de la persona en otra conversación |
| `LIMITE_DE_ENVIO` | Más de 30 mensajes o 10 adjuntos por minuto (configurable) |
| `ADJUNTO_NO_DISPONIBLE` | El adjunto no está pendiente, es de otra conversación o lo subió otra persona (R-CHT-05) |
| `ALMACEN_NO_DISPONIBLE` | MinIO no respondió |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `ContenidoDelMensaje` | Valida tipo y contenido; latitud y longitud como `BigDecimal` de 5 decimales |
| Átomo | `LimiteDeEnvio` | Ventana por persona; responde con `Retry-After` |
| Molécula | `MensajeRepositorio` | Bloquea la conversación, asigna secuencia y versión, inserta con idempotencia |
| Molécula | `AdjuntosDelChat` | Puerto `AlmacenDeArchivos` con ámbito `CHAT`; tipo por contenido; URL temporal |
| Organismo | `CU152EnviarMensaje` | Una transacción: mensaje + adjunto + evento + outbox |
| Página | Conversación en `apps/movil` y en `apps/portal-socios` | Composición, adjuntos, cámara, audio y mapa |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `conversaciones.evento_publicado` (fan-out en vivo) · `conversaciones.mensaje_recibido` (push, sin contenido) | Trabajo de retención: da de baja adjuntos `PENDIENTE` de más de 24 h | `PARTICIPANTE` · cliente o miembro ADMIN/ATENCIÓN |

## Interfaz

- **App y portal:** caja de texto con adjuntar (galería), cámara (instantánea), micrófono (mantener para grabar, soltar para enviar, deslizar para cancelar) y ubicación (punto GPS o elegido en el mapa OpenStreetMap con texto opcional; «Abrir en Google Maps / Apple Maps»). El mensaje aparece al instante como «enviando» y pasa a «enviado» con el `ack`; ante un error muestra «No se envió · Reintentar» sin perder lo escrito.

## Restricciones aplicables

`R-CHT-01` (contenido inmutable) · `R-CHT-02` (coherente con el tipo) · `R-CHT-05` (adjunto atado una vez).

## Evidencia que deja

`mensaje_chat` · `adjunto_chat` · `evento_conversacion` · outbox · `registro_acceso_datos` (lectura de adjuntos).

## Criterios de aceptación

```gherkin
Dado un cliente en su conversación con un socio
Cuando envía un texto dos veces con el mismo idCliente
Entonces existe un solo mensaje y las dos respuestas traen el mismo mensajeId

Dados dos envíos simultáneos en la misma conversación
Cuando el sistema los guarda
Entonces reciben las secuencias consecutivas sin huecos

Dado un archivo ejecutable renombrado como foto
Cuando la persona lo sube como adjunto
Entonces recibe 422 AP-CU152-03 y no se guarda nada

Dada una conversación bloqueada por el socio
Cuando el cliente envía un mensaje
Entonces recibe 409 AP-CU152-01

Dada una persona que ya envió 30 mensajes en el último minuto
Cuando envía otro
Entonces recibe 429 AP-CU152-05
```

## Ver también

[[CU-151 Iniciar una conversación con un socio]] · [[CU-153 Recibir mensajes en tiempo real y reanudar tras un corte]] · [[CU-154 Reaccionar a un mensaje]] · [[CU-155 Organizar la bandeja del socio en carpetas]] · [[CU-156 Bloquear, silenciar y apagar el visto]] · [[CU-157 Borrar un mensaje]] · [[CU-158 Denunciar un mensaje y moderarlo]] · [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]]
