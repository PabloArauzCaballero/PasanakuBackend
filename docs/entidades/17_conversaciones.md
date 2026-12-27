# Módulo 17 — Conversaciones

> **Pregunta de negocio que responde este módulo:**
> *¿Puede un cliente escribirle a un socio desde su tienda o un producto, y conversar en tiempo real
> con texto, fotos, audios, ubicación y reacciones, sin que un mensaje se pierda, llegue dos veces o
> quede expuesto a quien no participa de la conversación?*

Ficha escrita por la orquestadora de la Ola 3 del marketplace (`docs/trabajo/2026-12-05-marketplace-socios/OLA-3/`).
Sale de las decisiones D2, D9, D10, D14 y D16 de Pablo, de [[ADR-070 Servicio conversaciones]], de
[[ADR-071 Protocolo de tiempo real de conversaciones]], de los casos de uso CU-151 a CU-158 y de las reglas
`R-CHT-01` a `R-CHT-07` de `docs/Restricciones.md`. El módulo 16 lo reserva `kyc` (PR #596).

> [!warning] Tres límites que valen para todo el módulo
> 1. **Solo cliente ↔ socio** (D2). No hay chat entre clientes ni entre socios.
> 2. **Del lado del socio no conversa una persona, conversa el socio**: lo atienden sus miembros `ADMIN` o
>    `ATENCION` (D14), que este servicio conoce por la réplica `miembro_socio_chat`, nunca leyendo la base de
>    publicidad (regla 98.1.1).
> 3. **El contenido no sale del sistema** (D3, regla 90.2.4): ni moderación con IA externa ni el texto en el push.

La cadena de un mensaje es:

```
conversacion (cliente + socio) → mensaje_chat (secuencia por conversación, id_cliente idempotente)
  → evento_conversacion (versión por conversación: lo que se reanuda tras un corte)
  → outbox → fan-out a los sockets de cada réplica + aviso push en notificaciones (sin contenido)
```

## Paquete: Conversación

### `Conversacion` / `conversacion`

**Qué es.** El hilo único entre un cliente y un socio comercial. Hay a lo sumo uno por par (cliente, socio).

**Para qué sirve (negocio).** Que el cliente encuentre siempre la misma conversación con un socio, la inicie desde la
tienda o desde un producto (CU-151), y que el socio la ordene en sus carpetas (CU-155).

**Por qué debe existir.** Es la raíz de autorización: quien no es el cliente ni un miembro que atiende del socio no
ve nada de lo que cuelga de ella (404, sin contar por qué).

**A nivel de sistema.** `UNIQUE (cliente_id, socio_comercial_id)`; `socio_comercial_id` y `publicacion_origen_id`
apuntan a publicidad **sin clave foránea** (otro servicio, regla 98.1). `nombre_socio` es una foto del nombre público
al iniciar. `ultima_secuencia` y `ultima_version` se incrementan con la precondición en la escritura (R-CHT-04).
`bloqueada_por_cliente_en` y `bloqueada_por_socio_en` registran el bloqueo de cada lado (CU-156).

### `ParticipanteConversacion` / `participante_conversacion`

**Qué es.** El estado de una persona dentro de una conversación: su lado, hasta dónde le llegó, hasta dónde leyó, si
la silenció y si apagó el «visto» ahí.

**Para qué sirve (negocio).** Mostrar «entregado» y «visto», contar no leídos, silenciar avisos y apagar el visto
de forma selectiva (A3, CU-156).

**Por qué debe existir.** Del lado del socio atienden varias personas: el estado de lectura es de cada una, no del
socio. Sin esta fila no se puede saber qué vio cada quien.

**A nivel de sistema.** `UNIQUE (conversacion_id, usuario_id)`. Las secuencias solo crecen (`GREATEST` en el `UPDATE`,
R-CHT-04). Se crea al iniciar para el cliente y al primer acceso para cada miembro del socio.

### `PreferenciaChat` / `preferencia_chat`

**Qué es.** La preferencia global de chat de una persona: apagar el «visto» en todas sus conversaciones.

**Para qué sirve (negocio).** La opción global que pide A3, sin tener que apagarlo conversación por conversación.

**Por qué debe existir.** Una preferencia global no pertenece a ninguna conversación; guardarla en cada
participante obligaría a reescribir todas al cambiarla.

**A nivel de sistema.** Una fila por usuario (`UNIQUE usuario_id`). El visto efectivo = no global y no por
conversación (C3: recíproco).

### `MiembroSocioChat` / `miembro_socio_chat`

**Qué es.** Réplica local de los miembros de cada socio y su rol (`ADMIN`, `VENTAS`, `ATENCION`).

**Para qué sirve (negocio).** Decidir quién atiende los chats de un socio (ADMIN y ATENCION; VENTAS no, D14).

**Por qué debe existir.** La fuente de verdad de los miembros vive en publicidad (Ola 2). Consultarla por red en cada
mensaje haría depender el chat de otro servicio en el camino caliente; se replica por eventos con `version_origen`
para aplicar solo cambios más nuevos (regla 98.4.3, desfase declarado en ADR-070).

**A nivel de sistema.** `UNIQUE (socio_comercial_id, usuario_id)`; se actualiza solo si `version_origen` es mayor.
Un cambio que no se pudo aplicar deja la fila negada con su versión en `version_sin_aplicar` (la crea si no existía): no se vuelve
a abrir con una versión menor, y el reproceso de esa versión o una posterior la corrige y limpia la columna.
Mientras la Ola 2 no publique su evento, el puerto `MiembrosDelSocio` corre contra un doble declarado (regla 65).

### `CarpetaChat` / `carpeta_chat`

**Qué es.** Una carpeta con nombre y orden en la bandeja del socio.

**Para qué sirve (negocio).** Que el socio ordene sus chats («Pedidos», «Reclamos», «Mayoristas»…). Solo el socio
tiene carpetas (D2 y pedido literal); el cliente no las ve.

**Por qué debe existir.** Las carpetas son del equipo del socio (C2), no de cada persona: si cada miembro tuviera las
suyas, la bandeja compartida dejaría de serlo.

**A nivel de sistema.** `UNIQUE (socio_comercial_id, nombre)`; una conversación está en cero o una carpeta
(`conversacion.carpeta_chat_id`), y sólo en una carpeta de su mismo socio (R-CHT-06, que también impide que una carpeta
cambie de socio). Borrar una carpeta es lógico (`activa = false`) y deja sus conversaciones sin carpeta.

## Paquete: Mensajes

### `MensajeChat` / `mensaje_chat`

**Qué es.** Un mensaje de texto, imagen, instantánea, audio, ubicación o de sistema, con su secuencia dentro de la
conversación.

**Para qué sirve (negocio).** El corazón del chat (CU-152). La secuencia da el orden; el `id_cliente` hace que un
reintento del celular no duplique el mensaje.

**Por qué debe existir.** Es la evidencia de lo que se dijo: se conserva 2 años para disputas (D16) aunque se borre
«para todos», y por eso su contenido no se modifica nunca (R-CHT-01).

**A nivel de sistema.** `UNIQUE (conversacion_id, secuencia)` y `UNIQUE (autor_id, id_cliente)`. La ubicación es
`DECIMAL(8,5)` (≈ 1 m, nunca float, C10). `retener_hasta` se fija al enviar con la política configurada; el trabajo
de retención vacía el contenido (`contenido_purgado_en`) y da de baja el adjunto, sin borrar la fila; la base rechaza
la purga antes de `retener_hasta` o con una denuncia `ABIERTA`, y exige `retener_hasta > enviado_en` (R-CHT-01). R-CHT-02 exige
que el contenido sea coherente con el tipo.

### `AdjuntoChat` / `adjunto_chat`

**Qué es.** La foto, instantánea o audio subido para un mensaje, guardado en MinIO con su clave de objeto, tipo real,
tamaño y SHA-256 (ADR-034).

**Para qué sirve (negocio).** Mandar fotos, instantáneas de la cámara y audios (pedido literal).

**Por qué debe existir.** Se sube antes de enviar el mensaje (`PENDIENTE`) para que un corte de red no obligue a
reenviar el archivo, y se ata a un único mensaje (`ADJUNTO`). Nunca se guarda una URL pública: el binario lo entrega
el servicio con URL temporal y control de acceso.

**A nivel de sistema.** `mensaje_chat_id` único y nulo mientras está pendiente. Tipo decidido por los primeros bytes,
tamaño por ámbito (C9). Los pendientes no usados se dan de baja por el trabajo de retención.

### `ReaccionChat` / `reaccion_chat`

**Qué es.** La reacción de una persona a un mensaje, de una lista cerrada.

**Para qué sirve (negocio).** Reaccionar como en cualquier mensajería (CU-154).

**Por qué debe existir.** Una reacción no es un mensaje: no tiene secuencia ni retención propia.

**A nivel de sistema.** `UNIQUE (mensaje_chat_id, usuario_id)`: una por persona; cambiarla reemplaza. Lista cerrada
como concepto codificado (regla 97.4.7), no un emoji libre.

### `MensajeOculto` / `mensaje_oculto`

**Qué es.** La marca de que una persona borró un mensaje «para mí».

**Para qué sirve (negocio).** «Borrar para mí siempre» (D16, CU-157).

**Por qué debe existir.** Borrar para mí no cambia el mensaje para el otro lado ni para la evidencia; es una
preferencia de vista de una persona.

**A nivel de sistema.** `UNIQUE (mensaje_chat_id, usuario_id)`; idempotente.

### `DenunciaMensaje` / `denuncia_mensaje`

**Qué es.** La denuncia de un mensaje por quien lo recibió, con su motivo y su resolución por un moderador.

**Para qué sirve (negocio).** Denunciar acoso, fraude o datos personales y que una persona de la plataforma decida
(D16, CU-158).

**Por qué debe existir.** Retirar un mensaje afecta a quien lo escribió: pasa por una decisión registrada con quién y
cuándo, no por un contador automático (regla 91.4 por analogía).

**A nivel de sistema.** `UNIQUE (mensaje_chat_id, denunciada_por)`. `ABIERTA` → `PROCEDENTE` (el mensaje pasa a
`RETIRADO`) o `IMPROCEDENTE`, con la precondición en el `UPDATE`.

## Paquete: Tiempo real

### `EventoConversacion` / `evento_conversacion`

**Qué es.** El registro ordenado de todo lo que cambió en una conversación: mensaje nuevo, borrado, retirado,
reacción, entregado, visto.

**Para qué sirve (negocio).** Que la app y el portal reanuden después de un corte desde la última versión que
conocían, sin perder ni duplicar nada (entrega «exactamente una vez percibida», CU-153).

**Por qué debe existir.** El socket no es entrega garantizada; la versión por conversación sí lo es. Sin este feed,
reanudar exigiría recargar todo.

**A nivel de sistema.** Append-only (R-CHT-03). `UNIQUE (conversacion_id, version)`. `datos` no lleva el texto del
mensaje: lleva identificadores, y el cliente pide el mensaje por la API.

### `BoletoTiempoReal` / `boleto_tiempo_real`

**Qué es.** Un boleto de un solo uso y 60 segundos para autenticar la conexión WebSocket.

**Para qué sirve (negocio).** Que el navegador del portal y la app abran el socket sin poner el token de sesión en la
URL (regla 90.2.2) ni depender de cabeceras que el navegador no deja mandar (ADR-071).

**Por qué debe existir.** El boleto se pide con la sesión por HTTP y se presenta en el primer mensaje del socket;
guardarlo permite exigir un solo uso entre réplicas.

**A nivel de sistema.** Solo el SHA-256 del boleto (`hash_boleto`, regla 90.2.9). `consumido_en` se marca con la
precondición `consumido_en IS NULL AND vence_en > now()` en la escritura. La base sostiene el un-uso aunque la app falle (R-CHT-07):
`consumido_en` no vuelve a `NULL` ni se reescribe, el boleto no se re-arma y `vence_en <= emitido_en + 5 min`.

## Paquete: Soporte (ADR-075)

### `TicketAtencion` / `ticket_atencion`

**Qué es.** El pedido de ayuda de una persona a soporte, con su categoría, prioridad, estado, responsable y vencimientos.

**Para qué sirve (negocio).** Que la persona siga su problema con un código y que el equipo sepa qué vence antes (CU-160, CU-161).

**Por qué debe existir.** Es la raíz de autorización: lo ve la persona que lo abrió y quien tiene `TICKET_ATENDER`; nadie más. No es un reclamo formal, que vive en `cumplimiento` (CU-52).

**A nivel de sistema.** `UNIQUE (persona_id, id_cliente)` hace idempotente la apertura. Los vencimientos se calculan en horario de atención y se guardan. `proximo_vencimiento_en` es el que ordena la bandeja, y queda en `NULL` en pausa, resuelto o cerrado. R-TKT-02 y R-TKT-04 sostienen la máquina de estados en la base.

### `MensajeTicket` / `mensaje_ticket`

**Qué es.** Lo que se dijeron la persona y soporte.

**Para qué sirve (negocio).** Conversar sin perder ni repetir mensajes.

**Por qué debe existir.** Es la evidencia de qué se le respondió a la persona.

**A nivel de sistema.** Append-only (R-TKT-01). `secuencia` única por ticket; `UNIQUE (autor_id, id_cliente)`. La base exige que el autor sea de su lado (R-TKT-03).

### `NotaTicket` / `nota_ticket`

**Qué es.** Una nota interna del equipo sobre un ticket.

**Para qué sirve (negocio).** Pasarse contexto entre operadores.

**Por qué debe existir.** Vive aparte del hilo para que ninguna consulta de mensajes la pueda devolver por error.

**A nivel de sistema.** Append-only. Ninguna ruta de participante la lee; el evento que la acompaña lleva solo su id y no se difunde a la persona.

### `EventoTicket` / `evento_ticket`

**Qué es.** El historial del ticket: apertura, toma, reasignación, prioridad, estado, notas y mensajes.

**Para qué sirve (negocio).** Responder quién hizo qué y cuándo.

**Por qué debe existir.** Una atención sobre la plata de alguien tiene que poder reconstruirse.

**A nivel de sistema.** Append-only. `UNIQUE (ticket_atencion_id, version)`. `actor_id` es `NULL` cuando actuó el sistema. `datos` no lleva el texto de mensajes ni de notas.

### `AdjuntoTicket` / `adjunto_ticket`

**Qué es.** Una foto subida a un ticket.

**Para qué sirve (negocio).** Mostrar un comprobante o una pantalla.

**Por qué debe existir.** El archivo vive en el almacén (ADR-034); acá queda su dueño, su huella y su estado.

**A nivel de sistema.** Nace `PENDIENTE`; un mensaje lo ata una vez (R-TKT-03). La clave del objeto no sale del servicio.

### `EncuestaTicket` / `encuesta_ticket`

**Qué es.** Cómo calificó la persona la atención de un ticket ya cerrado: de 1 a 5 y, si quiere, un comentario.

**Para qué sirve (negocio).** Saber si la ayuda sirvió, contado por quien la pidió.

**Por qué debe existir.** Los plazos cumplidos no dicen si el problema se resolvió.

**A nivel de sistema.** Una por ticket (`UNIQUE`), solo de un ticket cerrado (R-TKT-06) e inmutable: append-only.

### `RespuestaGuardada` / `respuesta_guardada`

**Qué es.** Un texto que el equipo de soporte reutiliza, con un título para encontrarlo.

**Para qué sirve (negocio).** Contestar igual y más rápido lo que se pregunta seguido.

**Por qué debe existir.** Sin una fuente común, cada operador copia de sus propias notas y las respuestas se contradicen.

**A nivel de sistema.** La usa cualquiera con `TICKET_ATENDER`; la crea, cambia o archiva solo quien tiene `RESPUESTA_SOPORTE_EDITAR`, porque es texto que sale a nombre de la empresa. `version` evita pisar el cambio de otra persona; el título no se repite entre las activas (R-TKT-07). Archivar no borra. Nunca se envía sola: se copia al borrador.

### `VersionRespuestaGuardada` / `version_respuesta_guardada`

**Qué es.** Cómo quedó una respuesta guardada después de cada cambio, y quién lo hizo.

**Para qué sirve (negocio).** Saber qué texto usaba el equipo en una fecha y quién lo cambió.

**Por qué debe existir.** Es texto que sale a nombre de la empresa: sin historial no se puede explicar por qué se dijo algo.

**A nivel de sistema.** Una fila por versión (`UNIQUE (respuesta_guardada_id, version)`), escrita en la misma transacción que el cambio. Archivar también deja la suya. Append-only.

### `ReclamoEntrega` / `reclamo_entrega`

**Qué es.** El reclamo de un negocio que entregó una compra y no recibió el código del cliente.

**Para qué sirve (negocio).** Que una persona de soporte escuche a los dos y decida a quién le corresponde el dinero retenido.

**Por qué debe existir.** Sin caso ni plazo, el dinero vuelve solo al cliente al vencer la retención aunque el negocio haya entregado.

**A nivel de sistema.** Su `id` es el `reclamoId` de publicidad: el mismo evento dos veces no abre otro. Cuelga de un ticket del cliente. La resolución se escribe una vez (R-TKT-05) y sale por `conversaciones.reclamo_de_entrega_resuelto`; este servicio no mueve dinero.

### `OperadorSoporte` / `operador_soporte`

**Qué es.** Quién usa la bandeja de soporte, con el alias que ven sus compañeros.

**Para qué sirve (negocio).** Elegir a quién reasignar un ticket.

**Por qué debe existir.** El permiso de otra persona vive en identidad; abrir la bandeja con `TICKET_ATENDER` en el token es la prueba local de que lo tiene.

**A nivel de sistema.** Una fila por operador. Solo se reasigna a quien tuvo actividad dentro de la ventana configurada. El alias no se muestra a la persona.
