# Plan — MKT Ola 3 · L2: tiempo real, reanudación, Kong y push

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend · Rama: `claude/mkt-ola3-L2-tiempo-real` (desde
  `origin/claude/marketplace-ola3-plan`, PR #619 sin mergear) · Predecesor: esqueleto H3.S0 de la orquestadora.
- Resultado observable: un dispositivo pide un boleto con su JWT, abre `GET /api/v1/conversaciones/tiempo-real`
  (subprotocolo `aportaya.chat.v1`) por Kong, se autentica con el boleto en el primer marco, envía mensajes con `ack`
  idempotente, recibe en orden los eventos de sus conversaciones aunque el mensaje se haya guardado en otra réplica,
  reanuda sin pérdidas ni duplicados tras un corte, y el otro lado recibe un push sin contenido por `notificaciones`.
- Kill-test: un segundo `autenticar` con el mismo boleto que NO cierre con 4401, o una reanudación tras corte que
  entregue un evento repetido o salteado.

## Alcance
- IN: exactamente «archivos L2» de `OLA-3/LOTES-OLA-3.md`.
- OUT (congelado o de otro lote): `conversaciones.yaml`, `tiempo-real-v1.md`, `build.gradle.kts`, `application*.yml` de
  conversaciones (L1), `SeguridadWebTest`, `ArquitecturaTest`, `BarridoTest`, `ArranqueTest`, puertos congelados, rutas
  REST de L1, `aplicacion/` de notificaciones, `sql/**` fuera de la semilla 31 y `sembrar.sql`.
- Dependencias contra doble declarado (regla 65), tres niveles cada uno:
  - `EnvioDeMensajes` / `AccesoAConversaciones` / `MiembrosDelSocio` (L1): doble de prueba que escribe las filas reales
    del modelo 17 (conversación, participantes, mensaje, `evento_conversacion`, outbox) como lo promete el contrato.
  - FCM / APNs (A4, `DECISION_REQUIRED` de Pablo): doble `ProveedorDePushSimulado` + adaptadores reales detrás de
    bandera apagada.
  - Origen de los tokens de dispositivo: `notificaciones.canal_vinculado` (tipo `PUSH`, dueño notificaciones); no hay
    contrato de alta del token → brecha registrada.

## Ambigüedades registradas
| # | Pregunta | Supuesto tomado | A quién |
|---|---|---|---|
| L2-A1 | Categoría del evento notificable `CHAT_MENSAJE_NUEVO` | `SOPORTE`, no obligatorio, `PUSH` solo (igual que `TICKET_ACTUALIZADO`): no es marketing, el usuario lo puede silenciar | Pablo |
| L2-A2 | CU-80 deja una fila en la bandeja por cada aviso (D-15): cada mensaje de chat crea una notificación en la bandeja | Se acepta (no se toca `aplicacion/` de notificaciones); registrar si se quiere excluir el chat de la bandeja | Pablo |
| L2-A3 | `canal_vinculado` no guarda la plataforma (Android/iOS) del token | FCM HTTP v1 entrega a Android e iOS con el token de FCM; APNs directo queda como adaptador alternativo por configuración | Pablo (A4) |
| L2-A4 | Recorte del feed a 30 días «por partición»: `evento_conversacion` no está particionada y es append-only (UPDATE/DELETE revocados); `boleto_tiempo_real` no tiene `DELETE` para `svc_conversaciones` | El feed se trata como fuera de ventana por `ocurrido_en` (409/`resincronizar`), sin borrar; `TrabajoDeBoletosYFeed` no se crea. Brecha a la orquestadora | Orquestadora |

## H1 — Tiempo real del chat y push (H3.S2.M1–M7)
**CA:** los de «L2» en `LOTES-OLA-3.md` (boleto, socket, reanudación, fan-out, entregado/visto, Kong, push).
**DoD:** bloque DoD de L2 en `LOTES-OLA-3.md` con salidas literales en `evidencia/`; regla 98.8 y 90.6 en el reporte.
**Estado:** HECHO contra dobles declarados (L1, FCM/APNs, tokens): ver REPORTE «No cubierto»

### H1.S1 — Servicio conversaciones: boleto, socket, feed, lectura y fan-out
**CA:** Dado un participante con sesión, cuando abre el socket con un boleto válido, entonces recibe `listo`, sus
eventos faltantes en orden y los nuevos en vivo; con un boleto reusado se cierra 4401.
**DoD:** `./gradlew :servicios:conversaciones:spotlessApply test webTest integrationTest` en verde.
**Estado:** HECHO (contra el doble de L1)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S2.M1 | Boleto: `emitirBoletoDeTiempoReal` (256 bits base64url, SHA-256 en base, un uso, 60 s) y su consumo con la precondición en el `UPDATE` | boleto reusado / vencido / de sesión revocada → cierre 4401 | `:servicios:conversaciones:integrationTest --tests '*CU153Boleto*'` + webTest del boleto | HECHO ([evidencia](evidencia/H3.S2.M1.txt)) |
| H3.S2.M2 | Manejador WebSocket `aportaya.chat.v1`: autenticar en 5 s, enviar→`ack`/`error`, `leido`, `escribiendo`, ping/pong, lista blanca, ≤ 64 KB, cierres | marco inválido → `error AP-RT-01` sin cerrar; > 64 KB → 1009; sin autenticar → 4408; idCliente repetido → `ack repetido:true` | `integrationTest --tests '*CU153Socket*'` (StandardWebSocketClient real) | HECHO ([evidencia](evidencia/H3.S2.M2.txt)) |
| H3.S2.M3 | Reanudación por versión y `listarEventosDeConversacion` (tope 500, 409 `AP-CU153-02`) | corte a mitad de 100 → 100 aplicados, 0 perdidos, 0 duplicados, en orden | `integrationTest --tests '*CU153Reanudacion*'` | HECHO ([evidencia](evidencia/H3.S2.M3.txt); el marco `reanudar` del socket se prueba en M2) |
| H3.S2.M4 | Fan-out por Kafka (`evento_publicado`, grupo `conversaciones-tiempo-real-<instancia>`, desde el final), cola por socket acotada | mensaje en réplica A llega a socket en B; Kafka caído → se guarda y la reanudación completa | `integrationTest --tests '*CU153DosReplicas*'` (Kafka real) | HECHO ([evidencia](evidencia/H3.S2.M4.txt)) |
| H3.S2.M5 | `marcarLectura` (REST y marco `leido`): `GREATEST`, `ENTREGADO` siempre, `VISTO` solo sin visto apagado, `evento_conversacion` + outbox | visto apagado → el otro lado no recibe `VISTO`; fuera de rango → 422 `AP-CU153-03` | `integrationTest --tests '*CU153Lectura*'` + `webTest --tests '*TiempoRealWebTest*'` | HECHO ([evidencia](evidencia/H3.S2.M5.txt)) |
| H3.S2.M6 | Kong: route exacta `/conversaciones/tiempo-real` sin `jwt`, con `rate-limiting` por IP; timeouts ≥ 75 s para conversaciones; humo | `generar_gateway.py --verificar` y `test_generar_gateway.py` verdes; upgrade 101 por Kong real y 4401 sin boleto | `python3 scripts/test_generar_gateway.py` + humo contra Kong 3.9.1 en docker | HECHO ([evidencia](evidencia/H3.S2.M6.txt)) |
| H3.S2.M7 | Push: `ConsumidorDeMensajesDeChatKafka` → CU-80 (PUSH, `CHAT_MENSAJE_NUEVO`), semilla 31, puerto `ProveedorDePush` (FCM/APNs tras bandera + doble 3 niveles) | duplicado → un push; silenciada → ninguno; token inválido → canal marcado, sin reintento infinito; proveedor caído → reintento con tope | `./gradlew :servicios:notificaciones:test integrationTest --tests '*chat*'` + `generar_semillas.py` ×2 | HECHO ([evidencia](evidencia/H3.S2.M7.txt)) |
| H3.S2.M8 | DoD de cierre del lote (gates, 98.8, p95, seguridad 90.6), REPORTE, PR a `dev` | todos los comandos DoD con salida literal en `evidencia/` | ver `REPORTE.md` | A MEDIAS — CI del head final de #642 (`3da2246be`) y de dev: 0 rojos ([ci-remota](evidencia/H3.S2.M8-ci-remota.txt)); suites re-corridas sobre dev ([corridas](evidencia/H3.S2.M8-cierre-corridas.txt)); p95 1048 ms, Kafka caido y duplicado con salida; **falta** la traza distribuida punta a punta de 98.8.5 (sin collector en la sesion). Ver REPORTE «A medias» ([gradle](evidencia/H3.S2.M8-dod-gradle.txt), [python](evidencia/H3.S2.M8-dod-python.txt), [seguridad](evidencia/H3.S2.M8-seguridad.txt)) · Reverificado 2026-12-07: sigue A MEDIAS solo por la traza distribuida de 98.8.5. Qué anda: todo lo demás del DoD (arriba). Qué no anda: no hay salida de una traza con `correlationId` cruzando conversaciones ↔ notificaciones en un collector. Qué falta exactamente: levantar el stack de observabilidad del lote D (Collector + Tempo, `despliegue/`), disparar un mensaje del chat y pegar la traza con el mismo `correlationId` en ambos servicios; no se pudo en esta sesión (sin stack completo ni collector). Dónde quedó: código y suites en `dev`, sin cambios |
| H3.S2.M9 | Prueba de contrato (98.8.2) contra el productor REAL de L1 (ya en dev): `evento_publicado` y `mensaje_recibido` reales cumplen el esquema y el consumidor del fan-out los entiende | 3 pruebas: correcto, limite (`version` como cadena), invalido (carga ilegible/sin conversacion) | `integrationTest --tests '*ContratoConL1RealResilienciaTest*'` → 3/3 | HECHO ([evidencia](evidencia/H3.S2.M8-cierre-corridas.txt)) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| L1 no está en `dev`: no hay implementación real de `EnvioDeMensajes`/`AccesoAConversaciones`/`MiembrosDelSocio` | Sin bean, el socket no puede autenticar ni enviar | `ObjectProvider`: sin bean el socket cierra 1011 y la ruta responde sin efecto; pruebas contra doble declarado (regla 65) |
| Testcontainers Kafka en conversaciones (sin `commons-codec` explícito en `build.gradle.kts`, congelado) | La prueba de dos réplicas no arranca | El lockfile ya trae `commons-codec` en `testRuntimeClasspath`; si falla, brecha a la orquestadora |
| Kong real no disponible en la sesión | No hay humo 101 contra Kong | `docker run kong:3.9.1` con la config generada; si no hay imagen, BLOQUEADO con evidencia |

## Cambios al plan (relevo 2)
- H3.S2.M6 sumó el arreglo del orden del handshake (bug hallado por el humo contra Kong real) y `CU153ArranqueDelSocketTest`.
- H3.S2.M8 sumó: nombres de prueba = gherkin de CU-153 (`verificar_criterios.py` del CI), barrido de 300 líneas y
  `sin-umbral-literal` (partición de `CU153SocketTest`, `LatidosDelSocket`, `BaseDePushDelChat`, límites a configuración),
  y el merge de `origin/dev` (#613) con generados regenerados.
- Decisión nueva L2-A5 (límite de Kong 60/min por IP, timeouts 75 s) y L2-A6 (texto fijo del push): ver REPORTE.

## H2 — Arreglos de la revisión R0 del PR #642 (veredicto FAIL, head `8b950a651`)

Fuente: comentario «R0 FAIL» en #642 y `veredictos/R0-642.md` (PR #650, rama `claude/mkt-rev-642`, `b2071ee9c`).
Base: `origin/dev` (`f6a5b889f`) y `origin/claude/marketplace-ola3-plan` (#619, `a88524248`) mergeados sin conflicto;
generados regenerados (`generar_ddl`, `catalogo_de_datos --escribir`, `inyectar_metadata`, `generar_gateway`,
`generar_semillas`) con 0 diff.

**Ampliación de alcance (declarada):** los hallazgos 1 y 2 no se cierran dentro de «archivos L2». La revisora fija el
arreglo exacto y el pedido de la arregladora es cerrarlos de raíz. Se tocan, y solo para esto:
`plataforma/comun-web/.../seguridad/ConfiguracionDeSeguridad.java` (una ruta abierta, con comentario),
`scripts/modelo.py` (`RUTAS_PUBLICAS`, dato que el gate ya lee: **no** se toca la lógica de `verificar_seguridad.py`
ni nada de `scripts/ci/`) y `plataforma/comun-pruebas/src/test/resources/seguridad/salidas-sensibles-conocidas.txt`
(una línea con su justificación). Queda registrado para que la orquestadora/Pablo lo confirmen (L2-A7).

**CA:** Dado el head arreglado, cuando corre la CI de #642, entonces no hay jobs en rojo atribuibles a L2 y cada hallazgo
tiene una prueba que falla sin el arreglo y pasa con él.
**DoD:** `spotlessApply`, `testBarrido`, `verificar_criterios.py`, suites de conversaciones y notificaciones en verde;
`gh pr checks 642` sin rojos propios.
**Estado:** EN CURSO — falta H3.S2.R11 (CI del head) y H3.S2.R9b (BLOQUEADO, DECISION_REQUIRED)

| ID | Hallazgo | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S2.R1 | 1 · ALTA · `permitAll()` fuera de la guardia central | la ruta del socket se abre en `ConfiguracionDeSeguridad`, está en `RUTAS_PUBLICAS` y `SeguridadDelSocket` no existe; el handshake sin JWT sigue dando 101 | `verificar_seguridad.py` EXIT=0 + `integrationTest --tests '*CU153Socket*' '*CU153Arranque*'` | HECHO ([evidencia](evidencia/R0-arreglos-R1.txt)) |
| H3.S2.R2 | 2 · ALTA · token de dispositivo en la URL de APNs | el barrido declara la salida con su justificación | `./gradlew :plataforma:comun-pruebas:testBarrido` verde | HECHO ([evidencia](evidencia/R0-arreglos-R2.txt)) |
| H3.S2.R3 | 3 · MEDIA · cliente lento cierra 4500 | un socket que no lee se cierra con 1008 | prueba nueva de contrapresión (falla con 4500 antes, pasa con 1008 después) | HECHO ([evidencia](evidencia/R0-arreglos-R3-R8.txt)) |
| H3.S2.R4 | 4 · MEDIA · sin límite de marcos ni 4429 | ráfaga de marcos → `error` de límite y luego cierre 4429; los `AP-RT-02` cuentan como inválidos; uso normal no cierra | pruebas de ráfaga (rojas antes, verdes después) | HECHO ([evidencia](evidencia/R0-arreglos-R3-R8.txt)) |
| H3.S2.R5 | 5 · MEDIA · revocación con el socket abierto sin prueba (M5, M6 vivos) | revocar y `enviar` → 4401 con 0 filas; revalidación periódica → 4401 | 2 pruebas nuevas + mutantes M5 y M6 muertos | HECHO ([evidencia](evidencia/R0-arreglos-R3-R8.txt)) |
| H3.S2.R6 | 6 · MEDIA · `escribiendo` S→C sin prueba (M9 vivo) | miembro pasado a VENTAS recibe 0 `escribiendo` | prueba nueva + mutante M9 muerto | HECHO ([evidencia](evidencia/R0-arreglos-R3-R8.txt)) |
| H3.S2.R7 | 7 · MEDIA · caída del puerto de acceso cierra 4403 | ante caída no se entrega ni se cierra con 4403; solo la ausencia confirmada cierra 4403 | prueba de caída (4403 antes; sin cierre después) | HECHO ([evidencia](evidencia/R0-arreglos-R3-R8.txt)) |
| H3.S2.R8 | 8 · BAJA · marco binario cierra 1003 | un marco binario da `error AP-RT-01` y cuenta como inválido | prueba nueva (1003 antes) | HECHO ([evidencia](evidencia/R0-arreglos-R3-R8.txt)) |
| H3.S2.R9a | 9 · BAJA · tope de emisión de boletos no atómico | dos emisiones concurrentes con el tope a uno → 1 emitida y 1 429 (15 rondas) | `integrationTest --tests '*CU153BoletoTest*'` (roja antes: ronda 1 emitió 2) | HECHO ([evidencia](evidencia/R0-arreglos-R9.txt)) |
| H3.S2.R9b | 9 · BAJA · `boleto_tiempo_real` sin purga | boletos consumidos o vencidos hace > 1 día se purgan por lote | prueba del trabajo de purga | BLOQUEADO — `DECISION_REQUIRED`: `svc_conversaciones` no tiene DELETE sobre la tabla (sql/00_base/03_permisos.sql:17); conceder el permiso es un cambio de esquema fuera del lote. Destraba: orquestadora/Pablo (ver evidencia R9) |
| H3.S2.R10 | 10 · BAJA · REPORTE abre con 100 % y la CI roja | la primera línea del REPORTE refleja el avance calculado y el estado de la CI | lectura de `REPORTE.md` línea 3 contra `gh pr checks 642` | HECHO (línea 3 de [REPORTE](REPORTE.md)) |
| H3.S2.R11 | Cierre: gates locales, CI del head, comentario «LISTO PARA R1» | CI toda verde y sin conflicto | `gh pr checks 642` | HECHO — head final `3da2246be`: 13 success, 5 skipped, 0 rojos; #642 mergeado ([evidencia](evidencia/H3.S2.M8-ci-remota.txt)) |

## H3 — Arreglo de la revisión R1 de #642 (veredicto FAIL, head `acbd0db9f`)

**CA:** Dado `PushDelChatResilienciaTest`, cuando se corre 10 veces seguidas con `--rerun`, entonces las 10 salen verdes (antes 8 de 12 rojas).
**DoD:** 10 corridas exit 0, merge de `dev` sin diff tras regenerar, gates Gradle de notificaciones y conversaciones en verde.
**Estado:** HECHO

| ID | Hallazgo | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S2.R12 | R1-1 · ALTA · TEST_BUG · prueba intermitente: el reloj fijo conserva nanosegundos y Postgres redondea a µs, `disponible_en` queda 1 µs después del `ahora` del lote | el reloj de la prueba y el despachador trabajan en microsegundos; sin tocar timeouts ni reintentos | 10 × `./gradlew -q :servicios:notificaciones:integrationTest --tests '*PushDelChatResilienciaTest' --rerun` exit 0 | HECHO ([evidencia](evidencia/R1-1-diez-corridas.txt)) |
