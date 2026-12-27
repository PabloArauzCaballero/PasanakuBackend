# Servicio `conversaciones`

Modulo 17 de la boveda — Conversaciones del marketplace.

> **Este README enlaza, no repite.** La especificacion esta en `docs/CasosDeUso/`;
> un dato en dos lugares diverge.

| | |
| --- | --- |
| **Esquema** | `conversaciones` |
| **Rol de base** | `svc_conversaciones` |
| **Prefijos de ruta** | `/conversaciones` |
| **Contrato** | [`openapi/conversaciones.yaml`](src/main/resources/openapi/conversaciones.yaml) |
| **Paquete** | `bo.aportaya.conversaciones` |
| **Decisiones** | ADR-070 (el servicio) · ADR-071 (protocolo de tiempo real) |
| **Tiempo real** | [`protocolo/tiempo-real-v1.md`](src/main/resources/protocolo/tiempo-real-v1.md) (`aportaya.chat.v1`) |
| **Lotes de la Ola 3** | `docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md` |

## Casos de uso

| CU | Nombre | Estado |
| --- | --- | --- |
| CU-151 | Iniciar una conversación con un socio | 501 · lote L1 |
| CU-152 | Enviar un mensaje al socio o al cliente | 501 · lote L1 |
| CU-153 | Recibir mensajes en tiempo real y reanudar tras un corte | 501 · lote L2 |
| CU-154 | Reaccionar a un mensaje | 501 · lote L1 |
| CU-155 | Organizar la bandeja del socio en carpetas | 501 · lote L1 |
| CU-156 | Bloquear, silenciar y apagar el visto | 501 · lote L1 |
| CU-157 | Borrar un mensaje | 501 · lote L1 |
| CU-158 | Denunciar un mensaje y moderarlo | 501 · lote L1 |
| CU-160 | Pedir ayuda y conversar con soporte | implementado (ADR-075) |
| CU-161 | Atender los tickets de soporte | implementado (ADR-075) |

## Eventos que emite

| Tema | Cuando |
| --- | --- |
| `aportaya.conversaciones.evento_publicado` | Todo cambio de una conversación (fan-out a los sockets, ADR-071) |
| `aportaya.conversaciones.mensaje_recibido` | Mensaje nuevo; lo consume notificaciones para el push, sin contenido |
| `aportaya.conversaciones.conversacion_iniciada` | Conversación nueva |
| `aportaya.conversaciones.mensaje_denunciado` | Denuncia de un mensaje |
| `aportaya.conversaciones.ticket_actualizado` | Todo cambio de un ticket, solo con identificadores. Con `visibleParaPersona = false` es interno: nadie se lo avisa a la persona |

## Eventos que consume

| Tema | De quien | Efecto |
| --- | --- | --- |
| `aportaya.conversaciones.evento_publicado` | este servicio (cada réplica, grupo propio) | Entrega en vivo a los sockets |
| miembros del socio con rol (contrato a publicar por la Ola 2) | publicidad | Réplica `miembro_socio_chat` |

## Trabajos programados

| Bloqueo | Cron | Que hace |
| --- | --- | --- |
| `TrabajoDeRetencion` | diario | Purga el contenido vencido (2 años) y da de baja adjuntos pendientes (lote L1) |
| `TrabajoDeSoporte` | horario | Cierra los tickets resueltos sin respuesta y da de baja las fotos abandonadas |
| `TrabajoDeBoletosYFeed` | horario | Vence boletos y recorta el feed de eventos a 30 días (lote L2) |

## Soporte: valores de prueba

El horario, los tiempos de respuesta y los topes de `aportaya.conversaciones.soporte` son **valores de prueba**. Los
define el negocio (ADR-075). Los vencimientos ya guardados no cambian al cambiarlos.

## Lo que este servicio NO puede hacer

- Leer el esquema de otro servicio. No tiene `GRANT`, y jOOQ no le genero las
  clases (invariante 11).
- Escribir el libro contable, salvo que sea `nucleo-financiero` (invariante 12).
- Usar JPA (ADR-016).
- Publicar a Kafka dentro de una transaccion: para eso esta el outbox (ADR-018).

## Como se trabaja acá

```bash
docker compose --profile base up -d --wait
./gradlew :servicios:conversaciones:generateJooq
./gradlew :servicios:conversaciones:bootRun
```

Skills: `arrancar-carril` primero, despues las diecinueve de todo carril de backend.
