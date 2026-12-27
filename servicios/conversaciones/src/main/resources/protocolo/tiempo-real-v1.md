# Protocolo de tiempo real de conversaciones — `aportaya.chat.v1`

> Equivalente AsyncAPI del canal en vivo del servicio `conversaciones` (el repo no usa AsyncAPI). Lo fija
> [[ADR-071 Protocolo de tiempo real de conversaciones]]; se versiona junto con `openapi/conversaciones.yaml` 0.1.0.
> Un cambio incompatible es `aportaya.chat.v2`, con convivencia de las dos versiones (regla 98.1.3).

## Conexión

| Qué | Valor |
|---|---|
| URL | `wss://<host>/api/v1/conversaciones/tiempo-real` (por Kong; ruta exacta **sin** plugin `jwt`, con `rate-limiting` por IP) |
| Subprotocolo | `Sec-WebSocket-Protocol: aportaya.chat.v1` (otro valor → el servidor no lo acepta y cierra 1002) |
| Autenticación | Boleto de `POST /api/v1/conversaciones/tiempo-real/boletos` (con el JWT), presentado en el **primer** marco. Nunca en la URL ni en cabeceras del handshake |
| Marcos | Texto JSON UTF-8, un objeto por marco, `tipo` obligatorio, campos en lista blanca (campo desconocido → `error AP-RT-01`), ≤ 64 KB |
| Latido | El servidor manda `ping` cada 25 s; el cliente responde `pong` con el mismo `n`. Dos `ping` sin `pong` → cierre 1001 |
| Reconexión | Backoff exponencial con jitter de 0,5 s a 30 s; **boleto nuevo en cada intento** |

## Autorización por conversación (cada marco, cada evento)

Cada marco C→S con `conversacionId` (`enviar`, `leido`, `escribiendo`) y cada `evento` o `escribiendo` S→C se autoriza
en ese momento contra el participante de la conversación o, del lado del socio, contra la réplica vigente de miembros
(`miembro_socio_chat`: `activo` y rol `ADMIN` o `ATENCION`). Una conversación ajena o inexistente → `error AP-RT-02`
(misma respuesta en los dos casos). Si un cambio de la réplica de miembros le quita el acceso a la persona, el servidor
desuscribe esas conversaciones en el acto (no recibe ningún evento más) y, si no le queda ninguna, cierra con 4403.
La sesión además se revalida cada 5 min y antes de cada `enviar` (sesión revocada → 4401).

## Marcos del cliente al servidor

### `autenticar` (obligatorio, primero, dentro de 5 s)
```json
{ "tipo": "autenticar", "boleto": "q0Xb…43+ caracteres…", "reanudar": [
  { "conversacionId": "8c1e…", "version": 40 },
  { "conversacionId": "1f9a…", "version": 0 } ] }
```
- `reanudar`: hasta 200 conversaciones con la última `version` aplicada en el dispositivo. Una conversación ajena se
  ignora sin contar por qué (BOLA). Responde `listo` y, por cada conversación, los eventos que faltan en orden.

### `enviar`
```json
{ "tipo": "enviar", "conversacionId": "8c1e…", "mensaje": {
  "idCliente": "b6f2…", "tipo": "UBICACION",
  "ubicacion": { "latitud": "-16.50000", "longitud": "-68.15000", "etiqueta": "Puerta principal" } } }
```
- `mensaje` es el mismo cuerpo que `EntradaMensaje` del contrato REST. Respuesta: `ack` o `error` con el `idCliente`.

### `leido`
```json
{ "tipo": "leido", "conversacionId": "8c1e…", "hastaSecuencia": 57 }
```

### `escribiendo` (efímero, no se persiste, máximo 1 cada 3 s por conversación)
```json
{ "tipo": "escribiendo", "conversacionId": "8c1e…" }
```

### `pong`
```json
{ "tipo": "pong", "n": 12 }
```

## Marcos del servidor al cliente

### `listo`
```json
{ "tipo": "listo", "usuarioId": "5d0c…", "servidor": "aportaya.chat.v1" }
```

### `ack`
```json
{ "tipo": "ack", "idCliente": "b6f2…", "mensajeId": "e71a…", "secuencia": 58, "version": 91, "repetido": false }
```
`repetido: true` cuando el `idCliente` ya existía: es el mismo mensaje, no uno nuevo.

### `evento`
```json
{ "tipo": "evento", "conversacionId": "8c1e…", "version": 91, "tipoEvento": "MENSAJE_NUEVO",
  "mensajeId": "e71a…", "mensaje": { "…": "el mismo esquema Mensaje del contrato REST" },
  "datos": {}, "ocurridoEn": "2026-12-05T14:32:00Z" }
```
| `tipoEvento` | `datos` |
|---|---|
| `MENSAJE_NUEVO` | — (el `mensaje` viaja completo) |
| `MENSAJE_BORRADO` | — (el cliente lo muestra como «Mensaje eliminado») |
| `MENSAJE_RETIRADO` | — («Mensaje retirado por moderación») |
| `REACCION` | `{ "usuarioLado": "CLIENTE", "reaccion": "ME_GUSTA" \| null }` |
| `ENTREGADO` | `{ "lado": "SOCIO", "hastaSecuencia": 58 }` |
| `VISTO` | `{ "lado": "SOCIO", "hastaSecuencia": 58 }` — solo si nadie apagó el visto (C3) |
| `CONVERSACION_ACTUALIZADA` | `{ "bloqueadaPorCliente": false, "bloqueadaPorSocio": true }` y, **solo hacia el lado del socio**, `carpetaId` |

Regla del cliente: aplicar si `version == local + 1`; si `version > local + 1`, pedir el hueco con
`GET /conversaciones/{id}/eventos?desdeVersion=local`; si `version <= local`, descartar.

### `escribiendo`
```json
{ "tipo": "escribiendo", "conversacionId": "8c1e…", "lado": "CLIENTE" }
```

### `resincronizar`
```json
{ "tipo": "resincronizar", "conversacionId": "8c1e…", "motivo": "VERSION_FUERA_DEL_FEED" }
```
El cliente recarga por REST (`listarMensajes` y `verConversacion`) y vuelve a reanudar desde `ultimaVersion`.

### `error` (el socket sigue abierto)
```json
{ "tipo": "error", "codigo": "AP-CU152-01", "idCliente": "b6f2…", "mensaje": "La conversación está bloqueada" }
```
| Código | Cuándo |
|---|---|
| `AP-CU15x-nn` | Los mismos de los casos de uso (bloqueada, contenido incoherente, límite de envío…) |
| `AP-RT-01` | Marco ilegible, sin `tipo`, con campos fuera de la lista blanca o de un tipo desconocido |
| `AP-RT-02` | `enviar`, `leido` o `escribiendo` sobre una conversación ajena o sin acceso vigente (se responde igual que inexistente) |
| `AP-RT-03` | Marco antes de `autenticar` |

### `novedad_soporte` (ADR-075, agregado 2026-12-25)
```json
{ "tipo": "novedad_soporte", "ticketId": "4b7d…", "secuencia": 12 }
```
Solo llega a una conexión abierta con un boleto de soporte (`POST /conversaciones/soporte/tiempo-real/boletos` para la
persona, `POST /conversaciones/soporte/atencion/tiempo-real/boletos` para el operador, que además recibe `version`).
**No trae contenido**: quien lo recibe pide lo nuevo por REST. Esa conexión no recibe nada del chat, y del cliente solo
acepta `autenticar` y `pong`; cualquier otro marco es `AP-RT-01`. Tras un corte no hay nada que reanudar: se pide por
REST desde la última secuencia conocida.

### `ping`
```json
{ "tipo": "ping", "n": 12 }
```

## Cierres

| Código | Motivo | Qué hace el cliente |
|---|---|---|
| 1000 | Cierre normal | Nada |
| 1001 | El servidor se va (despliegue) o sin `pong` | Reconecta ya, con boleto nuevo |
| 1002 | Subprotocolo distinto de `aportaya.chat.v1` | Actualizar la app |
| 1008 | Tres marcos inválidos en 10 s | Reconecta con backoff |
| 1009 | Marco mayor a 64 KB | Reconecta; el adjunto va por `subirAdjunto` |
| 1011 | Error interno | Reconecta con backoff |
| 4401 | Boleto inválido, vencido, usado o sesión revocada (`AP-CU153-01`) | Pide otro boleto; si falla con 401, vuelve a iniciar sesión |
| 4403 | La persona ya no tiene acceso a ninguna conversación del socket (p. ej. miembro del socio desactivado o pasado a VENTAS) | No reconecta sola; vuelve a la bandeja y la pide por REST |
| 4408 | No llegó `autenticar` en 5 s | Reconecta |
| 4429 | Demasiadas conexiones o envíos | Reconecta después del tiempo indicado |

## Privacidad (regla 90.2)

- Ningún boleto ni JWT se loguea ni viaja en una URL. Los logs llevan `conversacionId`, `mensajeId` y `correlationId`,
  nunca el texto, la ubicación ni el nombre de un adjunto.
- El push (`aportaya.conversaciones.mensaje_recibido`) no lleva contenido (C4).
