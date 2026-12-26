---
tags:
  - arquitectura
  - adr
  - marketplace
  - tiempo-real
titulo: "ADR-070 — Servicio conversaciones: el chat cliente ↔ socio del marketplace es un servicio propio"
estado: propuesta
fecha: 2026-12-05
---

# ADR-070 — Servicio `conversaciones`

> Decisión D9 de Pablo (2026-12-05): «Servicio nuevo `conversaciones` (con ADR), WebSocket por Kong y push real
> Firebase/APNs». Este ADR la fundamenta contra la regla 98.7 y fija sus límites. El protocolo de tiempo real está en
> [[ADR-071 Protocolo de tiempo real de conversaciones]]. Redactado por la orquestadora de la Ola 3
> (`docs/trabajo/2026-12-05-marketplace-socios/OLA-3/`); **pendiente de confirmación de Pablo** (H3.S1 del PLAN).

## Contexto

El marketplace (Olas 1 y 2) suma un chat tipo Messenger entre cliente y socio (D2): texto, fotos, instantáneas,
audios, ubicación en mapa (D10), reacciones, carpetas solo para el socio, bloquear, silenciar, apagar el «visto»
(A3), borrar para mí y para todos hasta 1 h, retención de 2 años y denuncias (D16). Hoy no existe nada de tiempo
real en el sistema: ningún WebSocket, SSE ni ruta de Kong con `Upgrade` (INVENTARIO B15).

[[ADR-014 Arquitectura de servicios]] fija un servicio por módulo y prohíbe crear servicios «porque queda más
ordenado». La regla 98.7 exige justificar uno nuevo con al menos una de cuatro razones. Las opciones reales eran
meter el chat en `publicidad` (dueño del socio y de la tienda, ADR-057), en `notificaciones` (dueño de los avisos),
o crear `conversaciones`.

## Decisión

**Un servicio Spring Boot nuevo, `conversaciones`, dueño del módulo 17 del modelo (esquema `conversaciones`, rol
`svc_conversaciones`, prefijo `/conversaciones`).** El 16 lo reserva `kyc` (PR #596).

1. **Datos propios (regla 98.1):** conversación, participante, mensaje, adjunto, reacción, mensaje oculto,
   carpeta, denuncia, feed de eventos, boleto de tiempo real, preferencias y la réplica de miembros del socio
   (`docs/entidades/17_conversaciones.puml`). Ninguna tabla de otro esquema se lee: `socio_comercial_id` y
   `publicacion_origen_id` son referencias **sin FK** a publicidad.
2. **Qué pide a otros servicios, y cómo:**

   | Necesita | Dueño | Cómo | Si no responde |
   |---|---|---|---|
   | Que el socio exista y esté ACTIVO, y su nombre público (al iniciar) | publicidad | `GET /publicidad/socios/{socioId}` (1.3.0, ya en el contrato) con timeout 2 s y circuit breaker | 503 `AP-CU151-03`, nada se crea (falla cerrado) |
   | Que el producto de origen exista (opcional) | publicidad | `GET /publicidad/catalogo/{publicacionId}` | se inicia sin contexto de producto y se declara |
   | Quién atiende los chats del socio (ADMIN/ATENCIÓN, D14) | publicidad (Ola 2) | **réplica** `miembro_socio_chat` por evento (contrato a publicar por la Ola 2); mientras tanto puerto `MiembrosDelSocio` contra un doble en 3 niveles (regla 65) | sin réplica, el socio no ve la bandeja (falla cerrado); desfase tolerable 60 s con alerta |
   | Nombre visible del cliente (nombre de pila + inicial) | identidad | puerto `NombresVisibles`; contrato a definir con identidad, doble mientras tanto | se muestra «Cliente» y se declara |
   | Push con la app cerrada | notificaciones | evento `aportaya.conversaciones.mensaje_recibido` por outbox; notificaciones lo despacha por su canal PUSH con proveedor FCM/APNs (doble hasta tener el proyecto de Pablo, A4) | el mensaje igual está en la bandeja del chat; el push es aviso, no entrega (ADR-035) |
   | Archivos | infraestructura | puerto `AlmacenDeArchivos` (ADR-034) con `AlmacenS3Adaptador` sobre MinIO, ámbito nuevo `CHAT` | 503 al subir; el mensaje no se envía sin su adjunto |

3. **Ningún dinero pasa por este servicio.** No calcula, promete ni mueve importes (regla 91 no aplica). Si un día el
   chat lleva «enlaces de pago», es un cambio con ADR propio (regla 90.1.11).
4. **Autorización en el servicio (regla 98.6):** cada operación valida el JWT y resuelve el objeto: el cliente de la
   conversación, o un miembro ACTIVO con rol ADMIN o ATENCIÓN del socio. Todo lo demás es 404 sin contar por qué.
   El moderador (`CONVERSACIONES_MODERAR`) ve solo el mensaje denunciado y deja rastro en `registro_acceso_datos`.
5. **Escala y despliegue:** nivel N3 en el descriptor (no es camino de dinero); dos réplicas posibles desde el día
   uno porque el fan-out entre réplicas va por Kafka (ADR-071). Las conexiones WebSocket son largas: este servicio
   se despliega y se escala por su cuenta, sin arrastrar a publicidad.
6. **Parámetros por configuración, no constantes (A2, C5, C8, C9):** retención 730 días, ventana de borrado para
   todos `PT1H`, 30 mensajes/min y 10 adjuntos/min por persona, imagen ≤ 10 MB, audio ≤ 5 MB y ≤ 5 min.

## Motivo

Cumple **tres** de las cuatro razones de la regla 98.7:

- **Ciclo de vida de datos propio y dueño claro:** el mensaje se conserva 2 años por disputas, se purga por
  retención, se modera y se borra «para todos»; nada de eso tiene relación con publicaciones, compras o campañas.
- **Escala y cadencia distintas:** miles de conexiones abiertas y mensajes por segundo frente a un catálogo de
  lectura; un pico de chats no puede degradar la compra con retención (CU-139) que vive en publicidad.
- **Perfil de riesgo distinto:** contenido generado por personas (acoso, fraude, datos personales) con moderación
  y denuncias; aislarlo deja a publicidad sin superficie de contenido libre.

No es «para que no crezca publicidad»: `notificaciones` tampoco sirve porque es salida de avisos de un solo sentido,
sin conversación ni estado de lectura entre dos partes, y su modelo (bandeja, envío, plantilla) no tiene secuencia ni
reanudación.

## Alternativas descartadas

| Alternativa | Por qué no |
|---|---|
| **Módulo dentro de `publicidad`** | Mezcla contenido libre de personas con el catálogo y la compra; un WebSocket con miles de conexiones en el mismo proceso que la retención de dinero de CU-139. Cumpliría la letra de ADR-057 y rompería la estabilidad del camino de compra. |
| **Dentro de `notificaciones`** | Es de un solo sentido; no modela conversación, lectura ni orden. Sumarle WebSocket lo vuelve dos servicios en uno. |
| **Proveedor SaaS de chat (Sendbird, Stream, Firebase Firestore)** | El texto de las personas saldría del sistema (D3, regla 90.2.4), con un tercero no acordado y costo por usuario activo. |
| **Polling o SSE en vez de WebSocket** | SSE es de un solo sentido y obliga a otra conexión para enviar; el polling no da «lo más sincronizado y fluido posible» (pedido literal). Ver ADR-071. |
| **Leer `representante_socio_comercial` de la base de publicidad** | Prohibido por la regla 98.1.1. Réplica por evento con versión. |

## Consecuencias

- Un servicio más para operar: repositorio de código, descriptor, Kong, compose, alertas y guardia. Lo absorbe el
  mismo esqueleto generado (`scripts/nuevo_servicio.py`) que los otros quince.
- Dependencia nueva del catálogo: `spring-boot-starter-websocket` (gestionada por el BOM de Spring Boot 3.5.16, sin
  versión propia; licencia Apache-2.0; resuelve el transporte WebSocket sin librerías de terceros).
- La Ola 2 tiene que publicar el evento de miembros del socio con rol (`publicidad.miembro_de_socio_actualizado`, con
  `version`). Hasta entonces la bandeja del socio corre contra un doble declarado y **no** se declara verificada.
- `AmbitoArchivo` de `plataforma/comun-archivos` suma el ámbito `CHAT` y `TipoPorContenido` reconoce WebP, M4A/AAC y
  Ogg/Opus por sus primeros bytes (lo hace el lote L1, con prueba de contrato del puerto).
- El backoffice necesita una pantalla de moderación de denuncias (PENDIENTE, fuera del tope de cuatro lotes).

## Cómo se verifica

- [ ] `python3 scripts/generar_ddl.py` sin deriva y `sql/aplicar.sql` EXIT=0 en PostgreSQL 16 real; R-CHT-01..05 en
      tres niveles (`OLA-3/evidencia/h3-invariantes-resultado.txt`).
- [ ] `svc_conversaciones` no tiene `SELECT` sobre ningún esquema ajeno (prueba en el mismo archivo).
- [ ] `./gradlew :servicios:conversaciones:compileJava test webTest` verdes y el servicio arranca con 501 transitorios.
- [ ] Matriz de autorización negativa por operación: sin token 401, otro rol 403, conversación ajena 404, miembro
      VENTAS 404 (lote L1).
- [ ] Caída de publicidad: iniciar responde 503 sin crear nada; caída de Kafka: los mensajes se guardan y el fan-out
      se recupera por reanudación (lotes L1 y L2, regla 98.8).
