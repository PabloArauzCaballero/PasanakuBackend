# Lotes de la Ola 3 — chat cliente ↔ socio (servicio `conversaciones`)

- Fecha: 2026-12-05 · Orquestadora: sesión del PR «MKT Ola 3: servicio conversaciones, contratos y CU (orquestadora)»
- Rama base de TODOS los lotes: `origin/claude/marketplace-ola3-plan` (trae el modelo 17, el DDL, R-CHT, ADR-070/071,
  CU-151…158, el contrato `conversaciones.yaml` 0.1.0, el protocolo `tiempo-real-v1.md` y el esqueleto con 501). Si
  ese PR ya está mergeado en `dev`, la base es `origin/dev`.
- Fuente de verdad: [PLAN.md](./PLAN.md) (este, el de la Ola 3; **no** el compartido) · [../DECISIONES.md](../DECISIONES.md) ·
  [[ADR-070 Servicio conversaciones]] · [[ADR-071 Protocolo de tiempo real de conversaciones]] · CU-151 a CU-158 ·
  `docs/entidades/17_conversaciones.{puml,md}` · `docs/Restricciones.md` §R-CHT ·
  `servicios/conversaciones/src/main/resources/openapi/conversaciones.yaml` 0.1.0 ·
  `servicios/conversaciones/src/main/resources/protocolo/tiempo-real-v1.md`.

## Regla de reparto

1. **Lotes disjuntos en archivos** (regla 70.4.9, `CLAUDE.md`): cada lote toca **solo** su lista. Un archivo que no
   está en tu lista es de otro lote, de la orquestadora o de otra ola, aunque «sea una línea».
2. **Congelado para los cuatro lotes** (solo la orquestadora lo cambia, con PR propio): `conversaciones.yaml`,
   `protocolo/tiempo-real-v1.md`, `docs/entidades/**`, `docs/Restricciones.md`, `docs/CasosDeUso/**`,
   `docs/Arquitectura/**`, `scripts/modelo.py`, `scripts/generar_ddl.py`, `sql/**` salvo lo que diga cada lista,
   `gradle/libs.versions.toml`, `servicios/conversaciones/build.gradle.kts`, `…/gradle.lockfile`, `descriptor.yml`,
   `README.md` del servicio, `Aplicacion.java`, `web/ConversacionesController.java`, los puertos
   `dominio/{Lado,RolDeSocio}.java`, `dominio/puertos/**`, `aplicacion/{EnvioDeMensajes,AccesoAConversaciones}.java`,
   `ArquitecturaTest`, `BarridoTest`, `ArranqueTest`, y **todo** lo de la Ola 1 (`LOTES-OLA-1.md`) y de la Ola 2 (`OLA-2/`).
3. **Si el contrato, el esquema o un puerto no alcanzan**, no se edita fuera de la lista: se registra la brecha en el
   `REPORTE.md` del lote con el cambio exacto que haría falta y se sigue contra un doble declarado en tres niveles
   (regla 65). La orquestadora lo agrega en un PR de contrato.
4. **Plan y reporte por lote**, nunca en el `PLAN.md` de la Ola 3 ni en el compartido:
   `docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L<n>/PLAN.md`, `REPORTE.md` y `evidencia/`.
5. Una rama y un PR a `dev` por lote, **sin merge** (lo hace la mergeadora tras la revisora ultra estricta).
6. **Archivos generados compartidos** (Kong, compose, `sql/60_semillas/sembrar.sql`, `manifiesto.json`, `yarn.lock`):
   están en la lista de UN lote. Si al rebasar chocan con la Ola 1, la Ola 2 o el PR #596 (`kyc`), **se regeneran** con
   su script; nunca se resuelve el conflicto a mano.

## Resumen

| Lote | Qué cierra | Microtareas (OLA-3/PLAN.md) | Rama sugerida | Depende de |
|---|---|---|---|---|
| L1 | Backend REST: iniciar, mensajes, adjuntos MinIO, reacciones, carpetas, bloqueo/silencio/visto, borrado, retención, denuncias, límite de envío, eventos de outbox | H3.S1.M1 – H3.S1.M9 | `claude/mkt-ola3-L1-conversaciones` | publicidad 1.3.0 (perfil del socio y producto) por HTTP; miembros del socio (Ola 2) y nombres (identidad) **contra doble** |
| L2 | Tiempo real: boleto, WebSocket `aportaya.chat.v1`, reanudación, fan-out por Kafka, entregado/visto, ruta WS en Kong, push en notificaciones con doble FCM/APNs | H3.S2.M1 – H3.S2.M7 | `claude/mkt-ola3-L2-tiempo-real` | `EnvioDeMensajes` y `AccesoAConversaciones` de L1 **contra doble** hasta que L1 esté en `dev`; Firebase/APNs **contra doble** (A4) |
| L3 | App Flutter: lista de chats, conversación, adjuntos, cámara, audio, mapa OSM, reacciones, preferencias, socket con reanudación | H3.S3.M1 – H3.S3.M6 | `claude/mkt-ola3-L3-app` | L1 y L2 **contra doble** (simulado con los ejemplos 0.1.0 + socket de prueba) hasta TEST |
| L4 | Bandeja del socio con carpetas en un paquete Angular propio `packages/chat-socios` (la Ola 2 no publicó `apps/portal-socios`) | H3.S4.M1 – H3.S4.M3 | `claude/mkt-ola3-L4-portal` | L1 y L2 **contra doble**; el esqueleto del portal de la Ola 2 cuando exista |

## Contratos entre lotes (además de OpenAPI y del protocolo)

### Puertos congelados (en el esqueleto)

| Puerto | Paquete | Implementa | Consume |
|---|---|---|---|
| `EnvioDeMensajes.enviar(actor, conversacionId, MensajeAEnviar) → MensajeGuardado` | `aplicacion` | L1 (`CU152EnviarMensaje`) | L1 (REST) y L2 (marco `enviar`) |
| `AccesoAConversaciones.ladoDe(actor, conversacionId) → Optional<Lado>` | `aplicacion` | L1 | L1 y L2 (`autenticar`, `reanudar`, `leido`) |
| `SociosDelMarketplace` | `dominio.puertos` | L1 (HTTP a publicidad 1.3.0) | L1 |
| `MiembrosDelSocio` | `dominio.puertos` | L1 (réplica `miembro_socio_chat`; doble hasta la Ola 2) | L1 y L2 |
| `NombresVisibles` | `dominio.puertos` | L1 (doble hasta contrato de identidad) | L1 |

### Eventos de outbox (los emite L1 en la misma transacción que el cambio; payload sin contenido de mensaje)

| Tópico | Clave | Payload (todas las claves obligatorias salvo `?`) | Consume |
|---|---|---|---|
| `aportaya.conversaciones.evento_publicado` | `conversacionId` | `conversacionId`, `version`, `tipoEvento`, `mensajeId?`, `clienteId`, `socioId`, `ocurridoEn` | L2 (fan-out a sockets; el socket pide el mensaje completo con `AccesoAConversaciones` + lectura de L1 o lo arma el propio L2 desde `evento_conversacion`) |
| `aportaya.conversaciones.mensaje_recibido` | `conversacionId` | `conversacionId`, `mensajeId`, `ladoDestino`, `destinatarios` (usuarios no silenciados ni bloqueados, máx. 20), `ocurridoEn` | L2 en `notificaciones` (push, plantilla `CHAT_MENSAJE_NUEVO`, sin texto ni nombre, C4) |
| `aportaya.conversaciones.conversacion_iniciada` | `conversacionId` | `conversacionId`, `clienteId`, `socioId`, `publicacionOrigenId?` | (nadie todavía; analítica Ola 2) |
| `aportaya.conversaciones.mensaje_denunciado` | `mensajeId` | `denunciaId`, `mensajeId`, `conversacionId`, `motivo` | (nadie todavía; backoffice H3.S5.M2) |

L1 regenera `contratos/esquemas-eventos/conversaciones.*.json` con `python3 scripts/registrar_esquemas.py extraer`
(ADR-064). L2 consume contra esos esquemas; mientras L1 no esté en `dev`, contra un doble que los cumpla.

## Archivos por lote (lista exacta; el verificador de disjunción las lee de acá)

Prefijo `SC` = `servicios/conversaciones/src/main/java/bo/aportaya/conversaciones` y `ST` =
`servicios/conversaciones/src/test/java/bo/aportaya/conversaciones` (en las listas van escritos completos).

```archivos L1
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/RutasDeConversaciones.java
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/RutasDeMensajes.java
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/RutasDeCarpetas.java
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/RutasDeModeracion.java
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/chat/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/aplicacion/chat/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/dominio/chat/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/infraestructura/chat/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/infraestructura/clientes/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/trabajos/TrabajoDeRetencion.java
servicios/conversaciones/src/main/resources/application.yml
servicios/conversaciones/src/main/resources/application-local.yml
servicios/conversaciones/src/main/resources/application-test.yml
servicios/conversaciones/src/main/resources/application-staging.yml
servicios/conversaciones/src/main/resources/application-production.yml
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/chat/
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/EsqueletoWebTest.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/SeguridadWebTest.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/ConversacionesWebTest.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/MensajesWebTest.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/CarpetasWebTest.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/ModeracionWebTest.java
servicios/conversaciones/src/test/resources/fixtures/
plataforma/comun-archivos/src/main/java/bo/aportaya/plataforma/archivos/AmbitoArchivo.java
plataforma/comun-archivos/src/main/java/bo/aportaya/plataforma/archivos/TipoPorContenido.java
plataforma/comun-archivos/src/test/java/bo/aportaya/plataforma/archivos/AmbitoChatTest.java
contratos/esquemas-eventos/conversaciones.evento_publicado.json
contratos/esquemas-eventos/conversaciones.mensaje_recibido.json
contratos/esquemas-eventos/conversaciones.conversacion_iniciada.json
contratos/esquemas-eventos/conversaciones.mensaje_denunciado.json
scripts/generar_compose.py
docker-compose.coolify.yml
despliegue/coolify/
postman/coleccion/conversaciones.postman_collection.json
postman/humo/conversaciones.humo.postman_collection.json
docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L1/
```

```archivos L2
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/RutasDeTiempoReal.java
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/web/tiempo_real/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/aplicacion/tiempo_real/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/dominio/tiempo_real/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/infraestructura/tiempo_real/
servicios/conversaciones/src/main/java/bo/aportaya/conversaciones/trabajos/TrabajoDeBoletosYFeed.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/tiempo_real/
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/EsqueletoDeTiempoRealWebTest.java
servicios/conversaciones/src/test/java/bo/aportaya/conversaciones/web/TiempoRealWebTest.java
scripts/generar_gateway.py
scripts/test_generar_gateway.py
despliegue/kong/kong.yml
despliegue/kong/kong.test.yml
despliegue/kong/kong.desplegado.yml
postman/kong/humo-kong.postman_collection.json
servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/consumo/ConsumidorDeMensajesDeChatKafka.java
servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/dominio/puertos/ProveedorDePush.java
servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/infraestructura/push/
servicios/notificaciones/src/main/resources/application.yml
servicios/notificaciones/src/test/java/bo/aportaya/notificaciones/chat/
infra/seeders/minimos/31-plantillas-del-chat.json
infra/seeders/minimos/manifiesto.json
sql/60_semillas/31-plantillas-del-chat.sql
sql/60_semillas/sembrar.sql
docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L2/
```

```archivos L3
apps/movil/lib/pantallas/conversaciones/
apps/movil/lib/dominio/puertos/grabadora_de_audio.dart
apps/movil/lib/dominio/puertos/ubicacion_del_dispositivo.dart
apps/movil/lib/dominio/puertos/canal_en_vivo.dart
apps/movil/lib/infraestructura/grabadora_de_audio_record.dart
apps/movil/lib/infraestructura/ubicacion_geolocator.dart
apps/movil/lib/infraestructura/canal_en_vivo_websocket.dart
apps/movil/lib/navegacion/rutas.dart
apps/movil/pubspec.yaml
apps/movil/pubspec.lock
apps/movil/ios/Runner/Info.plist
apps/movil/android/app/src/main/AndroidManifest.xml
apps/movil/test/conversaciones/
apps/movil/test/goldens/conversaciones/
packages/diseno_flutter/lib/organismos/chat/
packages/diseno_flutter/test/widget/chat/
packages/diseno_flutter/test/goldens/chat/
packages/simulado/ejemplos/conversaciones/
docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L3/
```

```archivos L4
packages/chat-socios/
yarn.lock
tsconfig.base.json
docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L4/
```

Notas de la lista: una ruta que termina en `/` es la carpeta entera (y nada fuera de ella). `apps/movil/lib/navegacion/rutas.dart`
lo toca L3 **solo** para importar y extender las rutas de `pantallas/conversaciones/` (una importación y una línea).
`yarn.lock` y `tsconfig.base.json` los toca L4 **solo** para registrar el workspace `@aportaya/chat-socios` y su alias
(`"@aportaya/chat-socios/*": ["packages/chat-socios/src/*"]`). El botón «Escribir al socio» en la página del socio y
en el producto vive en `pantallas/alianzas/` (Ola 1, L3): L3 de la Ola 3 entrega el widget
`BotonEscribirAlSocio` y su ruta; **insertarlo** en las pantallas de la tienda es la microtarea H3.S3.M7 que se hace
después de que el L3 de la Ola 1 esté en `dev` (una línea por pantalla, PR aparte).

---

## L1 — Backend REST, adjuntos, moderación y retención

**Microtareas:** H3.S1.M1 – H3.S1.M9 (CU-151, 152, 154, 155, 156, 157, 158).

**CA:**
- Iniciar dos veces con el mismo socio → la misma conversación (201 y 200, mismo `conversacionId`); socio inexistente o
  no ACTIVO → 404; publicidad caída o lenta (> 2 s) → 503 `AP-CU151-03` sin fila nueva; producto de otro socio → 422 `AP-CU151-02`.
- `enviarMensaje` con el mismo `idCliente` dos veces → mismo `mensajeId` y `secuencia` (201 y 200); dos envíos
  concurrentes en la misma conversación → secuencias consecutivas sin huecos; bloqueada → 409 `AP-CU152-01`; contenido
  incoherente → 422 `AP-CU152-02`; 31.º mensaje del minuto → 429 `AP-CU152-05` con `Retry-After`.
- `subirAdjunto`: un ejecutable renombrado `.jpg` → 422 `AP-CU152-03`; imagen > 10 MB o audio > 5 MB / 5 min → 422;
  se guarda en MinIO con clave opaca y SHA-256; `verAdjunto` da URL de 5 min y deja `registro_acceso_datos`.
- Autorización por objeto en **todas** las operaciones: sin token 401, otro rol 403, conversación ajena 404, miembro
  VENTAS 404 en la bandeja, cliente 404 en carpetas, moderador sin `CONVERSACIONES_MODERAR` 403.
- Borrar para todos a los 61 min → 409 `AP-CU157-01`; de otro autor → 422 `AP-CU157-02`; el trabajo de retención purga
  el contenido vencido (R-CHT-01) y da de baja el adjunto, sin borrar la fila.
- Denuncia doble → 409 `AP-CU158-02`; procedente → `RETIRADO` y evento `MENSAJE_RETIRADO`.
- Cada cambio inserta su `evento_conversacion` y su outbox en la misma transacción (los cuatro tópicos de arriba).
- Ningún log contiene texto, ubicación, nombre de archivo ni token (regla 90.2.1).

**DoD:**
```bash
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/      # sin deriva (L1 no toca el esquema)
docker run -d --rm --name pg-l1 --network host -e POSTGRES_DB=pasanaku -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=pasanaku mirror.gcr.io/library/postgres:16
(cd sql && PGPASSWORD=pasanaku psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)   # EXIT=0
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
docker tag mirror.gcr.io/library/postgres:16 postgres:16
./gradlew :plataforma:comun-archivos:test :servicios:conversaciones:spotlessApply :servicios:conversaciones:test :servicios:conversaciones:webTest :servicios:conversaciones:integrationTest :servicios:conversaciones:testBarrido --no-daemon
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py --servicio conversaciones && python3 -I scripts/verificar_boveda.py
python3 scripts/inventario_endpoints.py --check && python3 scripts/registrar_esquemas.py extraer && python3 scripts/registrar_esquemas.py --verificar
python3 scripts/generar_compose.py --coolify && python3 scripts/auditoria/verificar_limites_compose.py && git diff --stat
Concurrencia: dos enviarMensaje en paralelo (scripts/probar_concurrencia.sh o prueba Java) → secuencias 1 y 2 (pegar salida)
Caída de publicidad (regla 98.8): iniciarConversacion con publicidad apagada → 503 AP-CU151-03 y 0 filas (pegar salida)
```

### Prompt L1 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L1 de la Ola 3 del marketplace de AportaYa: el backend REST del servicio conversaciones.
Repo PasanakuBackend. Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20 plan, 30 evidencia, 40 reporte,
60, 65, 70, 80, 90, 96, 97, 98).

1. git fetch; creá la rama claude/mkt-ola3-L1-conversaciones desde origin/claude/marketplace-ola3-plan (o desde
   origin/dev si el PR de la orquestadora de la Ola 3 ya se mergeó). Leé primero, completos:
   docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES.md, OLA-3/PLAN.md, OLA-3/LOTES-OLA-3.md},
   docs/Arquitectura/ADR-070 Servicio conversaciones.md y ADR-071 Protocolo de tiempo real de conversaciones.md,
   docs/CasosDeUso/CU-151 a CU-158, docs/entidades/17_conversaciones.{puml,md}, docs/Restricciones.md §R-CHT,
   servicios/conversaciones/src/main/resources/openapi/conversaciones.yaml (0.1.0, CONGELADO) y ADR-034 (archivos).
2. Escribí tu plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L1/PLAN.md (hitos → subtareas → microtareas con
   CA y DoD; cerrás H3.S1.M1–M9 del PLAN de la Ola 3). No edites OLA-3/PLAN.md ni el PLAN.md compartido.
3. SOLO podés tocar los archivos de la lista «archivos L1» de OLA-3/LOTES-OLA-3.md. Los puertos congelados
   (dominio/puertos/**, dominio/{Lado,RolDeSocio}.java, aplicacion/{EnvioDeMensajes,AccesoAConversaciones}.java),
   ConversacionesController, build.gradle.kts y el contrato son de la orquestadora: si no alcanzan, registrá la brecha
   con el cambio exacto y seguí contra un doble en tres niveles (regla 65). RutasDeTiempoReal y todo lo de tiempo_real
   es de L2. Nunca DDL a mano.
4. Implementá con el patrón nativo de publicidad (CU139ComprarAAliado: organismo con la transacción, repositorio jOOQ
   con la precondición en la escritura, rutas por setter con ObjectProvider como RutasDeComprasAAliados):
   - Tus clases nuevas van en aplicacion/chat/, dominio/chat/, infraestructura/chat/, infraestructura/clientes/ y
     web/chat/ (mapeos); las rutas en tus cuatro Rutas*.java reemplazando cada 501.
   - CU-151: SociosDelMarketplace por HTTP a publicidad 1.3.0 (GET /publicidad/socios/{id} y GET /publicidad/catalogo/{id})
     con timeout aportaya.conversaciones.timeout-publicidad y circuit breaker (resilience4j, como los clientes de
     notificaciones/infraestructura/clientes); la llamada a publicidad se hace FUERA de la transacción. INSERT … ON
     CONFLICT (cliente_id, socio_comercial_id) DO NOTHING y relectura. Mensaje SISTEMA de contexto una vez por producto.
   - CU-152 = implementación de EnvioDeMensajes: SELECT … FOR UPDATE de la conversación, busca (autor, idCliente), si
     no existe incrementa ultima_secuencia y ultima_version (R-CHT-04), inserta mensaje_chat (retener_hasta = now +
     retencion-dias), ata el adjunto (R-CHT-05), inserta evento_conversacion MENSAJE_NUEVO y los eventos de outbox
     evento_publicado y mensaje_recibido (payloads de LOTES-OLA-3.md §Contratos), todo en una transacción. Latitud y
     longitud como BigDecimal de 5 decimales, nunca double. Límite de envío por persona (configuración, Retry-After).
   - Adjuntos: AmbitoArchivo.CHAT en plataforma/comun-archivos (imagen JPEG/PNG/WebP 10 MB; audio M4A/AAC y Ogg-Opus
     5 MB) y TipoPorContenido reconoce WebP, M4A/AAC y Ogg por sus primeros bytes, con AmbitoChatTest (correcto,
     límite, inválido). Configurá aportaya.archivos.* en application*.yml (env ARCHIVOS_URL/USUARIO/CLAVE/BUCKET, sin
     defaults para secretos, regla 90.3.4) y agregá esas variables a conversaciones en scripts/generar_compose.py
     (regenerá docker-compose.coolify.yml). verAdjunto: URL temporal de 5 min + registro_acceso_datos.
     Multipart (R1 N-4): en servicios/conversaciones/src/main/resources/application.yml poné
     spring.servlet.multipart.max-file-size: 10MB y max-request-size: 11MB (el default de Spring es 1 MB y
     corta la imagen antes de la validación); una imagen de 10 MB llega a la validación y una de 10 MB + 1 B da
     422 AP-CU152-03 (no 413 ni 500).
   - AccesoAConversaciones: cliente = conversacion.cliente_id; socio = MiembrosDelSocio con rol ADMIN o ATENCION
     activo. MiembrosDelSocio y NombresVisibles: implementaciones dobles DECLARADAS (perfil local/test) en tres niveles
     (ADMIN/ATENCION atienden; VENTAS e inactivo no; no miembro → vacío) y la réplica miembro_socio_chat lista para el
     evento de la Ola 2 (upsert solo si version_origen es mayor). Registrá en el REPORTE que la bandeja del socio queda
     verificada SOLO contra el doble.
   - CU-154, 155, 156, 157, 158 según sus CU, con la precondición en el UPDATE y cada cambio con su evento_conversacion.
   - TrabajoDeRetencion (ShedLock, por lotes): purga contenido vencido (R-CHT-01), da de baja adjuntos PENDIENTE > 24 h.
   - Eventos: regenerá contratos/esquemas-eventos/conversaciones.*.json con python3 scripts/registrar_esquemas.py extraer.
5. Pruebas (regla 80, 90): reemplazá cada fila de EsqueletoWebTest por las pruebas de su operación (nunca la borres
   sin reemplazo); webTest por área (ConversacionesWebTest, MensajesWebTest, CarpetasWebTest, ModeracionWebTest) con la
   matriz negativa COMPLETA (sin token 401, otro rol 403, conversación ajena 404, VENTAS 404, cada código 409/422/429);
   integrationTest contra PostgreSQL real (Testcontainers) en ST/chat/: idempotencia por idCliente, concurrencia de
   secuencias, R-CHT-01..05 traducidas a códigos del contrato (nunca 500), borrado con reloj fijo, retención,
   denuncias, y MinIO real (Testcontainers, imagen mirror) para adjuntos. Nombres de las pruebas de aceptación = los
   escenarios gherkin de CU-151..158 que son tuyos (scripts/verificar_criterios.py los compara; los de CU-153 son de L2).
6. Entorno: nohup dockerd & ; mirror.gcr.io/library/postgres:16 (Docker Hub da 429) --network host;
   docker tag mirror.gcr.io/library/postgres:16 postgres:16; TESTCONTAINERS_RYUK_DISABLED=true;
   BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku (jOOQ genera desde la base viva). Un solo build de Gradle a la vez.
7. DoD: corré los comandos de la sección «DoD» de L1 en OLA-3/LOTES-OLA-3.md y pegá salidas LITERALES en
   OLA-3/L1/evidencia/. Reporte de seguridad (regla 90.6: amenaza, control con archivo:línea, test negativo, resultado,
   riesgo residual) y prueba de caída de publicidad (regla 98.8). OLA-3/L1/REPORTE.md (regla 40, AVANCE en la primera
   línea, Completado / A medias / Pendiente, No cubierto con lo verificado solo contra dobles). Sin datos personales.
8. Commit (terminá el mensaje con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push a tu rama y abrí PR a
   dev «MKT Ola 3 · L1: conversaciones REST, adjuntos y moderación». Esperá la CI y corregí los rojos reales (nunca skip
   ni debilitar aserciones). NO mergees. Comentario final en el PR con SHAs, estado de la CI y la tabla de microtareas
   con su evidencia.
```

---

## L2 — Tiempo real, reanudación, Kong y push

**Microtareas:** H3.S2.M1 – H3.S2.M7 (CU-153 y el push).

**CA:**
- `emitirBoletoDeTiempoReal` devuelve un boleto de 256 bits, un uso, 60 s; la base guarda solo el SHA-256; boleto
  reusado, vencido o de sesión revocada → cierre 4401; sin `autenticar` en 5 s → 4408; marco > 64 KB → 1009.
- `enviar` por socket usa `EnvioDeMensajes` y responde `ack` (o `error` con el código del caso de uso); el mismo
  `idCliente` dos veces → `ack` con `repetido: true` y una sola fila.
- Corte a mitad de una ráfaga de 100 mensajes y reanudación con `reanudar` → 100 eventos aplicados, 0 perdidos,
  0 duplicados, en orden de versión; versión fuera del feed → `resincronizar` / 409 `AP-CU153-02`.
- Mensaje guardado en la réplica A llega al socket conectado en la réplica B (fan-out por Kafka con grupo por réplica).
- Autorización por conversación en cada marco y en cada evento (R0 H-7, ADR-071 §2): `enviar`, `leido` y `escribiendo`
  sobre una conversación ajena → `error AP-RT-02` (igual que inexistente); cada `evento`/`escribiendo` S→C se autoriza
  contra el participante o la réplica de miembros vigente; miembro ATENCIÓN desactivado o pasado a VENTAS → **0 eventos**
  tras el cambio de réplica, y sin otra conversación → cierre 4403.
- Kafka apagado: los envíos se guardan; al volver, la reanudación completa (regla 98.8).
- `VISTO` solo si ninguno apagó el visto (global o por conversación); `ENTREGADO` siempre (C3).
- Kong: ruta exacta `/conversaciones/tiempo-real` sin `jwt`, con `rate-limiting`; el `Upgrade` llega al servicio
  (101) y sin boleto se cierra con 4401. `generar_gateway.py --verificar` y `test_generar_gateway.py` verdes.
- Push: `notificaciones` consume `mensaje_recibido`, despacha por PUSH con la plantilla `CHAT_MENSAJE_NUEVO` (sin texto
  ni nombre) a través del puerto `ProveedorDePush`; adaptadores FCM y APNs detrás de bandera y un doble declarado en
  tres niveles (entregado; token inválido → se marca y no se reintenta sin fin; proveedor caído → reintento con
  backoff y tope) mientras no exista el proyecto de Pablo (A4). Silenciada → sin push. Idempotente por `message_id`.

**DoD:**
```bash
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/      # sin deriva fuera de tu semilla
(cd sql && PGPASSWORD=pasanaku psql -h 127.0.0.1 -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql)   # EXIT=0
python3 scripts/generar_semillas.py && python3 scripts/generar_semillas.py && git diff --exit-code -- sql/   # 2.ª corrida sin cambios
export BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku TESTCONTAINERS_RYUK_DISABLED=true
./gradlew :servicios:conversaciones:spotlessApply :servicios:conversaciones:test :servicios:conversaciones:webTest :servicios:conversaciones:integrationTest --no-daemon
./gradlew :servicios:notificaciones:spotlessApply :servicios:notificaciones:test :servicios:notificaciones:integrationTest --no-daemon
python3 scripts/generar_gateway.py && python3 scripts/generar_gateway.py --verificar && python3 scripts/test_generar_gateway.py
python3 scripts/verificar_pruebas_web.py && python3 scripts/verificar_criterios.py --servicio conversaciones && python3 scripts/listar_topicos.py
Prueba de dos réplicas y de Kafka caído (pegar salida) · latencia p95 de envío→evento con 50 mensajes (pegar medición)
```

### Prompt L2 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L2 de la Ola 3 del marketplace de AportaYa: el tiempo real del chat (WebSocket por Kong,
reanudación, fan-out entre réplicas) y el push en notificaciones. Repo PasanakuBackend. Seguí AGENTS.md y TODAS las
reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65, 70, 80, 90, 96, 97, 98). Leé también la skill realtime-websockets.

1. git fetch; creá la rama claude/mkt-ola3-L2-tiempo-real desde origin/claude/marketplace-ola3-plan (o origin/dev si
   el PR de la orquestadora de la Ola 3 ya se mergeó). Leé completos: docs/trabajo/2026-12-05-marketplace-socios/
   {DECISIONES.md, OLA-3/PLAN.md, OLA-3/LOTES-OLA-3.md}, ADR-071 Protocolo de tiempo real de conversaciones, ADR-070,
   ADR-060 (Kong), ADR-018 y ADR-064 (outbox y esquemas de eventos), CU-153, servicios/conversaciones/src/main/
   resources/protocolo/tiempo-real-v1.md y openapi/conversaciones.yaml (CONGELADOS), y en notificaciones:
   dominio/Canal.java, aplicacion/RespaldoDeCanales.java, consumo/*Kafka.java, infraestructura/simulado/.
2. Plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L2/PLAN.md (cerrás H3.S2.M1–M7). No edites OLA-3/PLAN.md.
3. SOLO podés tocar los archivos de «archivos L2» de OLA-3/LOTES-OLA-3.md. Las rutas REST de L1 y los puertos
   congelados no los tocás. EnvioDeMensajes y AccesoAConversaciones los implementa L1 en paralelo: programá contra las
   interfaces y probá contra un doble DECLARADO en tres niveles (correcto: guardado/repetido; límite: conversación
   bloqueada, 429; inválido: conversación ajena, dependencia caída). Nada se declara verificado contra L1 real hasta
   que L1 esté en dev. spring-boot-starter-websocket ya está en build.gradle.kts.
4. Construí (patrón nativo; dependencias por setter con ObjectProvider como RutasDeComprasAAliados, para no tocar
   SeguridadWebTest de L1):
   - RutasDeTiempoReal: emitirBoletoDeTiempoReal (boleto SecureRandom 256 bits base64url, solo SHA-256 en
     boleto_tiempo_real), listarEventosDeConversacion (desde evento_conversacion, tope 500, 409 AP-CU153-02 si la
     versión ya no está en el feed) y marcarLectura (GREATEST en el UPDATE, R-CHT-04; emite ENTREGADO y, si nadie
     apagó el visto, VISTO, con su evento_conversacion y outbox).
   - web/tiempo_real/: WebSocketConfigurer + manejador de /conversaciones/tiempo-real con subprotocolo
     aportaya.chat.v1; primer marco autenticar en 5 s; consumo del boleto con la precondición en la escritura;
     marcos con lista blanca de campos y ≤ 64 KB; ping 25 s; cierres 1000/1001/1002/1008/1009/1011/4401/4408/4429
     exactamente como tiempo-real-v1.md; revalidación de la sesión cada 5 min y antes de cada enviar.
   - Reanudación por versión y fan-out: consumidor de aportaya.conversaciones.evento_publicado con grupo
     conversaciones-tiempo-real-<instancia> (desde el final), entrega a los sockets de cliente y de miembros del socio
     (MiembrosDelSocio), sin estado crítico en memoria (skill realtime-websockets §5-6). Backpressure: cola por socket
     acotada; el lento se desconecta con 1008 y reanuda.
   - Kong: en scripts/generar_gateway.py una route exacta /conversaciones/tiempo-real SIN plugin jwt y CON
     rate-limiting por IP, y read/write timeout ≥ 75 s para el servicio conversaciones; regenerá los tres kong*.yml y
     el humo; agregá su prueba a test_generar_gateway.py. No uses protocols ws/wss (Kong OSS; el CI hace kong config parse).
   - notificaciones: ConsumidorDeMensajesDeChatKafka (idempotente por message_id, ADR-018) que despacha por el canal
     PUSH con la plantilla CHAT_MENSAJE_NUEVO (semilla nueva infra/seeders/minimos/31-plantillas-del-chat.json,
     registrada en manifiesto.json; python3 scripts/generar_semillas.py dos veces, la segunda sin cambios). Puerto
     ProveedorDePush con adaptadores FCM (HTTP v1) y APNs (HTTP/2, token JWT) detrás de bandera APAGADA y credenciales
     solo por variables de entorno sin default (regla 90.3.4); doble declarado en tres niveles mientras Pablo no dé el
     proyecto (A4, DECISION_REQUIRED). Resolvé de dónde salen los tokens de dispositivo SIN leer la base de identidad
     (regla 98.1.1): si no hay contrato, registralo como brecha y usá un doble.
5. Pruebas: webTest de las tres rutas con matriz negativa; integrationTest con cliente WebSocket real
   (StandardWebSocketClient) contra el servidor en puerto aleatorio y PostgreSQL real: boleto (un uso, vencido,
   revocado), autenticar tardío, marco inválido y gigante, enviar repetido, reanudación con corte a mitad de 100
   mensajes (0 perdidos/0 duplicados), dos instancias con Kafka real (Testcontainers) y Kafka apagado; latencia p95
   medida. En notificaciones: consumidor duplicado → un solo push; silenciada → ninguno; proveedor caído → reintento con
   tope. Nombres de las pruebas de aceptación = escenarios gherkin de CU-153.
6. Entorno: nohup dockerd & ; imágenes por mirror.gcr.io; docker tag mirror.gcr.io/library/postgres:16 postgres:16;
   TESTCONTAINERS_RYUK_DISABLED=true; BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5432/pasanaku. Un solo build de Gradle a la vez.
7. DoD: comandos de «DoD» de L2 en OLA-3/LOTES-OLA-3.md con salidas LITERALES en OLA-3/L2/evidencia/; regla 98.8
   completa (saltos, contrato, duplicado, caída, traza con correlationId, inconsistencia y su duración); reporte de
   seguridad (regla 90.6) con la búsqueda de boletos/JWT en logs y URLs. OLA-3/L2/REPORTE.md (regla 40, AVANCE en la
   primera línea, No cubierto con lo verificado solo contra dobles: L1, FCM/APNs, tokens de dispositivo).
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push y PR a dev
   «MKT Ola 3 · L2: tiempo real, Kong y push». Esperá la CI y corregí los rojos reales. NO mergees. Comentario final
   con SHAs, CI y la tabla de microtareas con evidencia.
```

---

## L3 — App Flutter: el chat del cliente

**Microtareas:** H3.S3.M1 – H3.S3.M6 (H3.S3.M7, insertar el botón en las pantallas de la tienda, queda para después
del merge del L3 de la Ola 1).

**CA:**
- Lista «Mensajes» con no leídos, último mensaje y hora; conversación con burbujas, estados enviando → enviado →
  entregado → visto (con texto, no solo color), «Mensaje eliminado» y «Mensaje retirado por moderación».
- Componer: texto, galería, cámara (instantánea), audio (mantener para grabar, soltar para enviar, deslizar para
  cancelar, ≤ 5 min), ubicación (GPS o punto elegido en el mapa OpenStreetMap con atribución, texto opcional, «Abrir
  en Google Maps / Apple Maps»), reacciones accesibles, borrar para mí / para todos (con tiempo restante), denunciar,
  bloquear, silenciar, visto por conversación y global.
- Socket con boleto nuevo en cada conexión, backoff con jitter, `reanudar` y dedupe por (conversación, versión);
  `idCliente` generado antes del primer intento y reusado en cada reintento; lo escrito nunca se pierde ante un error.
- Permiso denegado (cámara, micrófono, ubicación) → explica y ofrece Ajustes; sin permiso de ubicación → elegir en mapa.
- Cuatro estados por vista (regla 95.2), claro y oscuro, movimiento reducido, objetivos ≥ 48 dp, foco visible.

**DoD:**
```bash
cd packages/diseno_flutter && flutter test test/widget/chat
cd apps/movil && dart format --set-exit-if-changed lib test && dart analyze --fatal-infos && flutter test test/conversaciones
goldens en Linux con docker (memoria goldens-linux-docker; el job «App — goldens (Linux)» del CI es el árbitro)
capturas 3 viewports (360×800, 768×1024, 1280×800) × 2 temas de: lista de chats, conversación con los 6 tipos, grabando audio, mapa — mirarlas
```

### Prompt L3 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L3 de la Ola 3 del marketplace de AportaYa: el chat tipo Messenger en la app Flutter. Repo
PasanakuBackend. Seguí AGENTS.md (abrí y leé completos los SKILL.md obligatorios de apps/movil: D1, D2 y D4 —
pasanaku-diseno, pasanaku-app-movil-ux, pasanaku-movimiento, pasanaku-ui-componentes— y registralos en tu checkpoint),
las skills realtime-websockets y maps-geolocation, y TODAS las reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65,
70, 80, 90, 95).

1. git fetch; creá la rama claude/mkt-ola3-L3-app desde origin/claude/marketplace-ola3-plan (o origin/dev si el PR de
   la orquestadora de la Ola 3 ya se mergeó). Leé: docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES.md,
   OLA-3/PLAN.md, OLA-3/LOTES-OLA-3.md}, CU-151 a CU-158, ADR-071, servicios/conversaciones/src/main/resources/
   openapi/conversaciones.yaml 0.1.0 y protocolo/tiempo-real-v1.md (CONGELADOS), y lo que ya existe en apps/movil:
   lib/dominio/puertos/ (camara, avisos_push, conectividad, haptica), lib/infraestructura/, lib/pantallas/notificaciones/
   y lib/navegacion/rutas.dart.
2. Plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L3/PLAN.md (cerrás H3.S3.M1–M6). No edites OLA-3/PLAN.md.
3. SOLO podés tocar los archivos de «archivos L3» de OLA-3/LOTES-OLA-3.md. pantallas/alianzas/ es de la Ola 1: NO la
   toques; entregá el widget BotonEscribirAlSocio y la ruta, y dejá H3.S3.M7 (insertarlo en la página del socio y en el
   producto) como PENDIENTE declarado. Reusá antes de crear (regla 95.1): Cabecera, EstadoError, EstadoVacio, chips,
   tokens; nada de literales de color, espacio o tipografía. Componentes nuevos del sistema de diseño solo en
   packages/diseno_flutter/lib/organismos/chat/ (burbuja, barra de composición, selector de reacciones, tarjeta de
   ubicación, reproductor de audio), tontos y con semántica.
4. Backend: L1 y L2 se implementan en paralelo. Trabajá contra el cliente Dart generado (./gradlew
   :servicios:conversaciones:generarClientes, clientes/dart/conversaciones) y contra un DOBLE declarado: los ejemplos
   0.1.0 del simulado (generá packages/simulado/ejemplos/conversaciones/ con corepack + yarn workspace
   @aportaya/simulado ejemplos) y un canal en vivo falso que cumple tiempo-real-v1.md. Ejercitá los tres niveles:
   correcto (enviar/recibir/reanudar), límite (lista vacía, 50 mensajes, versión con hueco, audio de 5 min, mapa sin
   GPS) e inválido (4401, 1009, 409 bloqueada, 422 adjunto, 429 con Retry-After, red caída). Nada se declara
   verificado contra TEST hasta que L1 y L2 estén desplegados.
5. Dependencias nuevas (regla 90.4.2, justificá cada una en el REPORTE: qué resuelve, licencia, mantenimiento):
   web_socket_channel, flutter_map + latlong2 (teselas OSM con atribución visible y User-Agent propio, política de uso
   de OSM), record (grabar), just_audio o audioplayers (reproducir), geolocator, url_launcher. Permisos con textos en
   Info.plist (NSMicrophoneUsageDescription, NSLocationWhenInUseUsageDescription) y AndroidManifest (RECORD_AUDIO,
   ACCESS_FINE_LOCATION) — solo los que usás. Latitud y longitud como String decimal de 5 decimales, nunca double en
   el dominio de la app (C10).
6. Pruebas: widget tests de cada vista y componente (incluye semántica), unitarios del autómata de conexión y del
   dedupe por versión (tres niveles), goldens Linux por docker en claro/oscuro, capturas 3 viewports × 2 temas
   mirándolas de verdad (regla 95.7). dart format, dart analyze --fatal-infos y flutter test verdes.
7. DoD: comandos de «DoD» de L3 en OLA-3/LOTES-OLA-3.md, salidas LITERALES en OLA-3/L3/evidencia/; OLA-3/L3/REPORTE.md
   (regla 40, AVANCE en la primera línea, «No cubierto» con lo verificado solo contra el doble).
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push, PR a dev
   «MKT Ola 3 · L3: el chat en la app». Esperá la CI (goldens Linux y los de macOS cuando corran) y corregí los rojos
   reales; nunca regeneres un golden para tapar un cambio no buscado. NO mergees. Comentario final con SHAs, CI y la
   tabla de microtareas con evidencia.
```

---

## L4 — Bandeja del socio con carpetas (Angular)

**Microtareas:** H3.S4.M1 – H3.S4.M3.

**CA:**
- Paquete `@aportaya/chat-socios` (workspace nuevo en `packages/chat-socios/`, mismo estándar que `@aportaya/ui`:
  Angular 22, standalone, signals, OnPush, zoneless) con un contenedor `BandejaDelSocioComponent` (datos + socket) y
  componentes presentacionales hechos con `@aportaya/ui` (reusar antes de crear).
- Bandeja: columna de carpetas (Todas, Sin carpeta, propias con no leídas), crear/renombrar/borrar con confirmación,
  «Mover a…» accesible por teclado; lista con no leídos; conversación con texto, adjuntos (imagen y audio), ubicación
  con enlace a mapas, reacciones, borrar, bloquear, silenciar y visto.
- Socket del navegador con boleto (nunca token en la URL), backoff, `reanudar` y dedupe por versión.
- Miembro VENTAS: la bandeja muestra el estado «sin permiso» que orienta (regla 95.2.4); el servidor igual responde 404.
- Cuatro estados, claro/oscuro, foco visible, modal con foco atrapado y restaurado, WCAG 2.2 AA en lo tocado.
- Cuando la Ola 2 publique `apps/portal-socios`, montarlo es importar el contenedor en una ruta (fuera de este lote).

**DoD:**
```bash
corepack enable && yarn install
yarn workspace @aportaya/chat-socios typecheck && yarn workspace @aportaya/chat-socios lint && yarn workspace @aportaya/chat-socios test:front && yarn workspace @aportaya/chat-socios test:a11y
python3 scripts/verificar_frontend.py chat-socios
capturas 3 viewports × 2 temas de la bandeja con carpetas, conversación y estados vacío/error/sin permiso (página de prueba del paquete), inspeccionadas
```

### Prompt L4 (pegar completo en la ejecutora)

```text
Sos la EJECUTORA del lote L4 de la Ola 3 del marketplace de AportaYa: la bandeja de chats del socio con carpetas, en
Angular. Repo PasanakuBackend. Seguí AGENTS.md y TODAS las reglas de .claude/rules (00, 10, 20, 30, 40, 60, 65, 70,
80, 90, 95). Leé las skills angular-development, angular-signals-state, smart-dumb-components, atomic-design-components,
frontend-ux-states, frontend-accessibility, realtime-websockets y web-angular.

1. git fetch; creá la rama claude/mkt-ola3-L4-portal desde origin/claude/marketplace-ola3-plan (o origin/dev si el PR
   de la orquestadora de la Ola 3 ya se mergeó). Leé: docs/trabajo/2026-12-05-marketplace-socios/{DECISIONES.md,
   OLA-3/PLAN.md, OLA-3/LOTES-OLA-3.md}, CU-151 a CU-158 (sobre todo CU-155), ADR-071, el contrato
   openapi/conversaciones.yaml 0.1.0 y protocolo/tiempo-real-v1.md (CONGELADOS), y packages/ui como modelo de paquete.
2. Revisá si ya existe apps/portal-socios (Ola 2). Si existe, NO edites sus archivos: dejá tu contenedor listo para
   importarse y anotá en el REPORTE la línea exacta que la Ola 2 tendría que agregar. Si no existe, todo vive en tu
   paquete. Plan en docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L4/PLAN.md (cerrás H3.S4.M1–M3).
3. SOLO podés tocar los archivos de «archivos L4» de OLA-3/LOTES-OLA-3.md. yarn.lock y tsconfig.base.json solo para
   registrar el workspace @aportaya/chat-socios y su alias. Si te falta un componente de @aportaya/ui, componelo dentro
   de tu paquete y registrá la brecha (no edites packages/ui).
4. Backend: L1 y L2 se implementan en paralelo. Trabajá contra el cliente TypeScript generado (./gradlew
   :servicios:conversaciones:generarClientes) y contra un DOBLE declarado en tres niveles (correcto: bandeja, carpetas,
   mensajes, eventos en vivo; límite: 30 carpetas, bandeja vacía, versión con hueco; inválido: 404 de VENTAS, 409
   CARPETA_DUPLICADA, 4401 del socket, red caída). Nada se declara verificado contra TEST.
5. Construí: servicio de datos con signals (resource/httpResource), autómata de socket (boleto por POST, primer marco
   autenticar, backoff con jitter, reanudar, dedupe por (conversación, versión)), contenedor BandejaDelSocioComponent y
   componentes tontos (lista de carpetas, lista de conversaciones, conversación, burbuja, barra de composición,
   selector de reacciones, diálogos). Sin literales de color/espacio/tipografía (tokens de @aportaya/tokens).
6. Pruebas: unitarios del autómata y del servicio; component tests de cada vista con los cuatro estados; a11y con axe +
   teclado (foco, modal, «Mover a…» sin arrastrar); capturas 3 viewports × 2 temas mirándolas (regla 95.7).
7. DoD: comandos de «DoD» de L4 en OLA-3/LOTES-OLA-3.md, salidas LITERALES en OLA-3/L4/evidencia/; OLA-3/L4/REPORTE.md
   (regla 40, AVANCE en la primera línea, «No cubierto» con lo verificado solo contra el doble y la integración
   pendiente con apps/portal-socios).
8. Commit (terminá con Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>), push, PR a dev
   «MKT Ola 3 · L4: bandeja del socio con carpetas». Esperá la CI y corregí los rojos reales. NO mergees. Comentario
   final con SHAs, CI y la tabla de microtareas con evidencia.
```

---

## Verificación de disjunción (H3.S0.M8)

Comprueba que ningún archivo esté en dos lotes de la Ola 3, que ninguna carpeta de un lote contenga un archivo de otro,
y que ningún archivo de la Ola 3 esté en las listas de la Ola 1.

```bash
python3 - <<'EOF'
import re, pathlib, collections
def lotes(ruta):
    t = pathlib.Path(ruta).read_text()
    return {m[0]: [l.strip() for l in m[1].splitlines() if l.strip()] for m in re.findall(r'```archivos (L\d)\n(.*?)```', t, re.S)}
base = 'docs/trabajo/2026-12-05-marketplace-socios/'
o3, o1 = lotes(base + 'OLA-3/LOTES-OLA-3.md'), lotes(base + 'LOTES-OLA-1.md')
dueno = collections.defaultdict(list)
for l, fs in o3.items():
    for f in fs: dueno[f].append(l)
rep = {f: ls for f, ls in dueno.items() if len(ls) > 1}
pref = [(a, b) for a in dueno for b in dueno if a != b and a.endswith('/') and b.startswith(a) and dueno[a] != dueno[b]]
uno = {f for fs in o1.values() for f in fs}
cruce = sorted(f for f in dueno if f in uno or any(f.startswith(u) for u in uno if u.endswith('/')) or any(u.startswith(f) for u in uno if f.endswith('/')))
print({l: len(fs) for l, fs in o3.items()}, 'repetidos:', rep, 'carpeta de un lote con archivo de otro:', pref, 'cruce con la Ola 1:', cruce)
EOF
```
Salida pegada en `evidencia/h3-s0-m8-disjuncion.txt`.
