---
tags:
  - arquitectura
  - adr
  - tiempo-real
  - websocket
  - contratos
titulo: "ADR-071 — Protocolo de tiempo real de conversaciones: WebSocket por Kong, boleto de un uso, versión por conversación y reanudación"
estado: propuesta
fecha: 2026-12-05
---

# ADR-071 — Protocolo de tiempo real de conversaciones

> Contrato del canal en vivo del servicio `conversaciones` ([[ADR-070 Servicio conversaciones]]). El detalle de cada
> marco (frame) con sus campos y ejemplos vive en `servicios/conversaciones/src/main/resources/protocolo/tiempo-real-v1.md`
> (el repo no usa AsyncAPI; ese archivo es su equivalente y se versiona con el contrato OpenAPI). **Pendiente de
> confirmación de Pablo.**

## Contexto

El pedido es «lo más sincronizado y fluido posible», con «orden y entrega exactamente una vez percibida». Las redes
móviles cortan, Kong y Coolify reinician, y el servicio puede correr en más de una réplica. Además:

- El navegador **no deja** poner `Authorization` en un `new WebSocket(...)`, y un token en la URL queda en logs del
  borde y de cada salto (regla 90.2.2). Kong valida `jwt` solo por cabecera (`uri_param_names: []`, ADR-060).
- Kong OSS 3.9.1 proxya el `Upgrade` de WebSocket sobre rutas `http/https`; los protocolos `ws/wss` explícitos en la
  route no se usan (no hacen falta y `kong config parse` del CI es el árbitro).
- La entrega por socket no es garantizada (skill `realtime-websockets` §5): lo durable tiene que poder pedirse otra vez.

## Decisión

**1. Transporte.** Un WebSocket por dispositivo: `GET /api/v1/conversaciones/tiempo-real` con subprotocolo
`aportaya.chat.v1` (`Sec-WebSocket-Protocol`). Marcos de texto JSON, un objeto por marco, ≤ 64 KB (más → cierre
1009). Ping del servidor cada 25 s (Kong corta conexiones ociosas a los 60 s); sin `pong` en 2 pings → cierre 1001.

**2. Autenticación con boleto, nunca token en la URL.**
`POST /conversaciones/tiempo-real/boletos` (con el JWT de siempre, pasa por el `jwt` de Kong) devuelve un boleto
opaco de 256 bits, **un uso, 60 s**, atado al usuario y a la sesión; la base guarda solo su SHA-256
(`boleto_tiempo_real`). El primer marco del cliente tiene que ser `autenticar` dentro de 5 s. Kong publica la ruta
exacta `/conversaciones/tiempo-real` **sin** el plugin `jwt` (es la única excepción de este prefijo, declarada en
`generar_gateway.py`) pero **con** `rate-limiting` de conexiones por IP; la autenticación la hace el servicio
consumiendo el boleto con la precondición en la escritura (`consumido_en IS NULL AND vence_en > now()`). Sesión
revocada → el servicio cierra el socket con 4401 en la próxima revalidación (cada 5 min y antes de cada `enviar`).

**Autorización por conversación en cada marco y en cada evento (R0 H-7).** Revalidar la sesión no alcanza: cada
marco C→S que nombra una conversación (`enviar`, `leido`, `escribiendo`) y cada `evento`/`escribiendo` S→C se autoriza
**en ese momento** contra el participante de la conversación o, del lado del socio, contra la réplica vigente de
`miembro_socio_chat` (`activo = true` y rol `ADMIN` o `ATENCION`). Una conversación ajena o inexistente responde igual
(`error AP-RT-02`, sin revelar si existe). Un cambio en `miembro_socio_chat` que quita el acceso (baja, inactivo o paso a
`VENTAS`) **desuscribe en el acto** las conversaciones de ese socio en los sockets de esa persona y, si no le queda
ninguna, cierra con **4403**; desde ese cambio de réplica no recibe ni un evento más.

**3. Orden: dos contadores por conversación, asignados con la fila bloqueada.**
- `secuencia` ordena los **mensajes** (1, 2, 3…, sin huecos por conversación).
- `version` ordena **todo cambio** de la conversación (mensaje nuevo, borrado, retirado, reacción, entregado, visto,
  carpeta/bloqueo): cada cambio inserta una fila en `evento_conversacion` (append-only, R-CHT-03) en la **misma
  transacción** que el cambio y que el outbox.
- Se asignan con `SELECT … FOR UPDATE` de la conversación + `UPDATE … SET ultima_secuencia = ultima_secuencia + 1,
  ultima_version = ultima_version + 1` (R-CHT-04: nunca retroceden). Dos envíos concurrentes quedan serializados.

**4. Exactamente una vez percibida.**
- Envío idempotente: cada mensaje lleva `idCliente` (UUID generado por el celular **antes** del primer intento).
  `UNIQUE (autor_id, id_cliente)`; un reintento por REST o por socket devuelve el **mismo** `mensajeId` y `secuencia`
  (200 en vez de 201). El mismo `idCliente` en otra conversación → 422 `AP-CU152-04`.
- Recepción: el cliente aplica un evento solo si `version == ultimaVersionLocal + 1`; si llega uno mayor, pide el
  hueco; si llega uno menor o igual, lo descarta. Dedupe por `(conversacionId, version)` y por `mensajeId`.

**5. Reanudación.** Al (re)conectar, `autenticar` lleva `reanudar: [{conversacionId, version}]` con lo último aplicado
por cada conversación abierta en el dispositivo (máximo 200). El servidor reenvía de `evento_conversacion` lo que
falta en orden (≤ 500 eventos por conversación; si faltan más, manda `resincronizar` y el cliente recarga por REST
`GET /conversaciones/{id}/mensajes`) y recién después entra en vivo. El mismo hueco se puede pedir por REST:
`GET /conversaciones/{id}/eventos?desdeVersion=n`. El feed se conserva 30 días; más viejo → `resincronizar`.

**6. Fan-out entre réplicas por Kafka, no por memoria.** El relevo del outbox publica
`aportaya.conversaciones.evento_publicado` (clave = `conversacionId`, así el orden por conversación se conserva en la
partición). **Cada réplica** lo consume con un grupo propio (`conversaciones-tiempo-real-<instancia>`, desde el final)
y entrega a sus sockets suscritos a esa conversación, **autorizando cada entrega** contra el participante o la réplica
de miembros vigente (punto 2): el fan-out no confía en la suscripción hecha al conectar. Si una réplica pierde mensajes de Kafka, el cliente igual
detecta el hueco por versión y lo pide (punto 5). No hace falta Redis ni sesiones pegajosas.

**7. Marcos (resumen; el detalle con ejemplos está en `tiempo-real-v1.md`).**

| Dirección | `tipo` | Campos | Respuesta |
|---|---|---|---|
| C → S | `autenticar` | `boleto`, `reanudar[]` | `listo` o cierre 4401 |
| C → S | `enviar` | `idCliente`, `conversacionId`, `mensaje` (mismo cuerpo que REST `enviarMensaje`) | `ack` o `error` |
| C → S | `escribiendo` | `conversacionId` | — (efímero, sin persistir, máx 1 cada 3 s) |
| C → S | `leido` | `conversacionId`, `hastaSecuencia` | evento `VISTO`/`ENTREGADO` al otro lado |
| C → S | `pong` | `n` | — |
| S → C | `listo` | `usuarioId`, `servidor` | — |
| S → C | `ack` | `idCliente`, `mensajeId`, `secuencia`, `version`, `repetido` | — |
| S → C | `evento` | `conversacionId`, `version`, `tipoEvento`, `mensajeId?`, `datos` (identificadores, nunca el texto si el destinatario ya lo tiene por REST; el mensaje nuevo sí viaja completo) | el cliente lo aplica en orden |
| S → C | `escribiendo` | `conversacionId`, `lado` | — |
| S → C | `resincronizar` | `conversacionId`, `motivo` | el cliente recarga por REST |
| S → C | `error` | `codigo` (`AP-CU15x-nn` o `AP-RT-nn`), `idCliente?` | el socket sigue abierto |
| S → C | `ping` | `n` | `pong` |

**8. Cierres.** 1000 normal · 1001 el servidor se va (despliegue) → reconectar ya · 1008 marco inválido repetido
(3 en 10 s) · 1009 marco > 64 KB · 4401 sin autenticar, boleto inválido, vencido, usado o sesión revocada · 4403 sin acceso vigente a ninguna conversación del socket · 4408 sin
`autenticar` en 5 s · 4429 superó el límite de envío (además de `error` por mensaje) · 1011 error interno.
El cliente reconecta con backoff exponencial con *jitter* (0,5 s → 30 s) y pide un boleto nuevo en cada intento.

**9. «Visto» selectivo (A3, C3).** `leido` siempre actualiza la posición propia; el evento `VISTO` se emite al otro
lado solo si **ninguno** de los dos lo tiene apagado (global o en esa conversación). `ENTREGADO` viaja siempre.
Silenciar no cambia el tiempo real: solo suprime el push.

**10. Push.** Al guardar un mensaje, el outbox emite además `aportaya.conversaciones.mensaje_recibido` con
`conversacionId`, `mensajeId` y los `destinatarios` (usuarios del otro lado no silenciados ni bloqueados). Sin texto
ni nombre (C4). `notificaciones` lo despacha por su canal PUSH; la app lo descarta si la conversación está abierta.

## Motivo

- El boleto resuelve web y móvil con un solo mecanismo, sin token en la URL ni cookies de terceros, y con un uso
  verificable entre réplicas porque vive en la base.
- La versión por conversación es la única forma barata de garantizar orden y detectar huecos sin estado en memoria;
  la secuencia separada da un orden de mensajes sin huecos para la UI.
- Kafka ya está en la plataforma (ADR-018); usarlo para el fan-out evita sumar Redis pub/sub como dependencia de
  aplicación y conserva el orden por partición.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| JWT en la query (`?token=`) | Queda en logs de Kong, del proxy y del gateway (regla 90.2.2). |
| JWT en `Sec-WebSocket-Protocol` | Es un truco: el valor se refleja en la respuesta y en logs de proxies; además el JWT vive 15 min y el socket horas. |
| Cookie de sesión | La app móvil no usa cookies y el portal es otro origen; obligaría a CSRF en el handshake. |
| STOMP sobre WebSocket con broker en memoria | Un broker en memoria no cruza réplicas; un broker externo STOMP es otra infraestructura. El protocolo propio es chico y se prueba entero. |
| Redis pub/sub para el fan-out | Funciona, pero suma un cliente y un modo de falla nuevo al servicio; Kafka ya está y da orden por clave. |
| Solo `secuencia` (sin `version`) | No permite reanudar reacciones, borrados ni vistos: perderlos tras un corte es un error visible. |

## Consecuencias

- Kong: `generar_gateway.py` emite una route exacta `/conversaciones/tiempo-real` sin `jwt` y con `rate-limiting`
  por IP (lote L2). El servicio de Kong de `conversaciones` necesita `read_timeout`/`write_timeout` ≥ 75 s.
- El feed `evento_conversacion` crece sin techo: el trabajo de retención lo particiona o purga a los 30 días por
  DETACH (decisión del lote L1 con evidencia; append-only nunca se borra por fila).
- Los clientes (app y portal) implementan el mismo autómata de reconexión: se escribe una vez por cliente con pruebas
  de los tres niveles (correcto, corte a mitad, versión fuera de orden).

## Cómo se verifica

- [ ] Boleto reusado, vencido o de otra sesión → cierre 4401; sin `autenticar` en 5 s → 4408 (lote L2).
- [ ] Dos envíos concurrentes en la misma conversación → secuencias consecutivas sin huecos (lote L1).
- [ ] Reintento con el mismo `idCliente` → mismo `mensajeId`, sin fila nueva (lote L1).
- [ ] Corte a mitad de una ráfaga de 100 mensajes y reanudación → 100 aplicados, 0 duplicados, en orden (lote L2).
- [ ] Mensaje guardado en la réplica A llega a un socket de la réplica B (lote L2).
- [ ] `enviar`, `leido` y `escribiendo` sobre una conversación ajena → `error AP-RT-02`, igual que inexistente (lote L2).
- [ ] Miembro ATENCIÓN desactivado o pasado a VENTAS → 0 eventos tras el cambio de réplica; sin otra conversación → 4403 (lote L2).
- [ ] Kafka apagado: los envíos se guardan, el socket no recibe en vivo y al volver la reanudación completa (lote L2).
- [ ] Ninguna URL de Kong ni log del servicio contiene un boleto o un JWT (búsqueda en los logs del ensayo).
