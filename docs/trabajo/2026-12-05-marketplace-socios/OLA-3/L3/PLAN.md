# Plan — Ola 3 · L3: el chat del cliente en la app Flutter

- Fecha: 2026-12-05 · Repos afectados: PasanakuBackend (solo los archivos de «archivos L3» de `../LOTES-OLA-3.md`)
- Rama: `claude/mkt-ola3-L3-app` desde `origin/claude/marketplace-ola3-plan` (PR #619, sin merge en `dev`)
- Predecesor: orquestadora de la Ola 3 (H3.S0) · Cierra: H3.S3.M1 – H3.S3.M6 de `../PLAN.md` (H3.S3.M7 queda PENDIENTE)
- Resultado observable: un cliente con sesión abre «Mensajes» en la app, ve sus chats con no leídos, entra a uno y
  conversa con el socio como en un mensajero: texto, foto de la galería, instantánea de cámara, audio (mantener para
  grabar), ubicación en un mapa OSM, reacciones, borrar, denunciar, bloquear, silenciar y apagar el visto; los
  mensajes llegan en vivo por el socket y nada de lo escrito se pierde ante un error.
- Kill-test: con el canal en vivo falso mandando la versión 3 después de la 1, el hilo pide el hueco por REST y no
  muestra la 3 antes que la 2; y un envío con la red caída reintenta con el **mismo** `idCliente`.

## Skills leídas (checkpoint obligatorio de AGENTS.md)

D4 completas: `pasanaku-diseno`, `pasanaku-app-movil-ux`, `pasanaku-movimiento`, `pasanaku-ui-componentes`. Además
`realtime-websockets` y `maps-geolocation` (pedidas por el prompt L3). Reglas: 00, 10, 20, 30, 40, 60, 65, 70, 80, 90, 95.

## Alcance

- IN (lista exacta de `LOTES-OLA-3.md`, «archivos L3»):
  `apps/movil/lib/pantallas/conversaciones/` · `apps/movil/lib/dominio/puertos/{grabadora_de_audio,ubicacion_del_dispositivo,canal_en_vivo}.dart` ·
  `apps/movil/lib/infraestructura/{grabadora_de_audio_record,ubicacion_geolocator,canal_en_vivo_websocket}.dart` ·
  `apps/movil/lib/navegacion/rutas.dart` (una importación y una línea) · `apps/movil/pubspec.{yaml,lock}` ·
  `apps/movil/ios/Runner/Info.plist` · `apps/movil/android/app/src/main/AndroidManifest.xml` ·
  `apps/movil/test/conversaciones/` · `apps/movil/test/goldens/conversaciones/` ·
  `packages/diseno_flutter/lib/organismos/chat/` · `packages/diseno_flutter/test/{widget,goldens}/chat/` ·
  `packages/simulado/ejemplos/conversaciones/` · `docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L3/`.
- OUT: `pantallas/alianzas/` (Ola 1), el contrato y el protocolo (congelados), `clientes/dart/**`,
  `apps/movil/scripts/generar-clientes.sh`, `apps/movil/package.json`, `.github/**`, `OLA-3/PLAN.md`, el backend.

## Ambigüedades y brechas registradas (a confirmar con la orquestadora de la Ola 3)

| # | Pregunta / brecha | Supuesto tomado |
|---|---|---|
| B1 | El prompt pide trabajar «contra el cliente Dart generado». Usarlo exige `clientes/dart/conversaciones/{pubspec.yaml,lib/aportaya_cliente_conversaciones.dart}` versionados y agregar `conversaciones` al bucle de `apps/movil/scripts/generar-clientes.sh`: los tres archivos están **fuera** de la lista L3. | Adaptador REST propio con Dio (`pantallas/conversaciones/datos/`) detrás de un puerto, con DTO escritos contra el YAML 0.1.0 y una prueba de contrato que parsea los ejemplos del simulado generados del mismo YAML. Cambio exacto pedido a la orquestadora en el REPORTE. |
| B2 | `apps/movil/package.json` (`test:front`) lista carpetas fijas y **no** incluye `test/conversaciones`: la CI no correría las pruebas del lote. | Se corren locales con salida literal; se pide agregar `test/conversaciones` a `test:front` (fuera de lista). |
| B3 | El reproductor de audio y «Abrir en Maps» necesitan adaptadores de plugin; la lista solo trae infraestructura de grabadora, ubicación y canal. | Sus adaptadores viven en `pantallas/conversaciones/infraestructura/` (dentro de la lista), detrás de puertos del propio dominio del chat. |
| B4 | El gate `verificar_frontend.py movil` prohíbe `toStringAsFixed` y `double.parse` en `apps/movil/lib`. | Latitud y longitud se formatean y leen con aritmética entera de 5 decimales (C10): el dominio nunca guarda `double`. |
| B6 | `tiempo-real-v1.md` dice que con 4429 se «reconecta después del tiempo indicado» sin fijar dónde viaja ese tiempo. | El motivo del cierre trae los segundos como entero; si no se puede leer, el autómata espera el tope (30 s). Confirmar con L2. |
| B7 | La tabla de cierres incluye 4403 (sin acceso) y el autómata de S1.M4 no lo tenía. | Se agregó el estado `sinAcceso` (no reconecta sola) en S1.M5, con su prueba; la evidencia de S1.M4 se re-corrió en `l3-s1-m5-canal.txt`. |
| B8 | Centro del mapa sin GPS ni punto: no está fijado en el contrato ni en D10. | La Paz (`-16.50000, -68.15000`). Confirmar con producto. |
| B5 | Ventana de «borrar para todos»: 1 h configurable (D16, A2). | La app muestra el tiempo restante con 1 h; si el servidor responde `AP-CU157-01` (FUERA_DE_LA_VENTANA), manda el servidor. |

## H3.S3 — El chat del cliente en la app (hito del lote)

**CA:** Dado un cliente con sesión y el backend de conversaciones (o su doble declarado), cuando abre «Mensajes»,
entra a una conversación y usa cada tipo de mensaje y cada preferencia, entonces la UI refleja lo que el servidor
devuelve, en vivo, con los cuatro estados por vista, en claro y oscuro, con objetivos ≥ 48 dp y sin perder lo escrito.
**DoD:** los comandos de «DoD» de L3 en `LOTES-OLA-3.md` con salida literal en `evidencia/`; goldens Linux; capturas
3 viewports × 2 temas miradas; REPORTE con «No cubierto» (todo lo verificado solo contra el doble).
**Estado:** HECHO para M1–M6 del lote (29/30; H3.S3.M7 PENDIENTE, Ola 1)

### S1 = H3.S3.M1 — Puerto y cliente de conversaciones (REST + socket con reanudación)
**CA:** el hilo aplica los eventos en orden de versión, pide el hueco, descarta repetidos; el socket pide boleto
nuevo por intento, reconecta con backoff con jitter y reanuda; el envío reusa su `idCliente`.
**DoD:** `flutter test test/conversaciones/unidad` verde, con los tres niveles (correcto, límite, inválido).
**Estado:** HECHO (`evidencia/l3-s1-m7-cola.txt` corre toda `unidad/`). Decisión: el envío va por REST (idempotente por
`idCliente`); el socket se usa para recibir. El marco `enviar` queda disponible en `MarcosDelCliente` sin usarse.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S1.M1 | Modelo del dominio y lectura JSON estricta contra el contrato 0.1.0 + ejemplos del simulado generados | los ejemplos de `packages/simulado/ejemplos/conversaciones/` se leen; un campo obligatorio ausente falla | `flutter test test/conversaciones/unidad/json_test.dart` → All tests passed | HECHO (`evidencia/l3-s1-m1-json.txt`) |
| L3.S1.M2 | Coordenada de 5 decimales como texto (C10) | `-16.5` → `"-16.50000"`; 6 decimales o fuera de rango se rechazan | `flutter test test/conversaciones/unidad/coordenada_test.dart` | HECHO (`evidencia/l3-s1-m2-coordenada.txt`) |
| L3.S1.M3 | Aplicador de versiones (dedupe por conversación y versión) | `v == local+1` aplica; `v > local+1` pide hueco; `v <= local` descarta | `flutter test test/conversaciones/unidad/aplicador_test.dart` | HECHO (`evidencia/l3-s1-m3-aplicador.txt`) |
| L3.S1.M4 | Autómata de conexión puro (boleto, backoff 0,5–30 s con jitter, cierres 1000/1001/1002/1008/1009/1011/4401/4408/4429) | cada cierre lleva al estado de la tabla del protocolo | `flutter test test/conversaciones/unidad/automata_test.dart` | HECHO (`evidencia/l3-s1-m4-automata.txt`) |
| L3.S1.M5 | Marcos del protocolo (codificar/decodificar con lista blanca) + puerto `CanalEnVivo` + adaptador `web_socket_channel` probado contra un servidor WebSocket local de prueba | `autenticar` primero con `reanudar`; `pong` responde al `ping`; marco desconocido no rompe | `flutter test test/conversaciones/unidad/canal_test.dart` | HECHO (`evidencia/l3-s1-m5-canal.txt`) |
| L3.S1.M6 | Puerto REST `ApiDeConversaciones` + adaptador Dio y traducción de errores (401, 404, 409, 422, 429 Retry-After, red caída) | cada error del contrato llega como `FalloDelChat` tipado | `flutter test test/conversaciones/unidad/api_test.dart` | HECHO (`evidencia/l3-s1-m6-api.txt`) |
| L3.S1.M7 | Cola de envío: `idCliente` antes del primer intento, reusado en cada reintento, borrador preservado | dos reintentos → un mismo `idCliente`; error 422 → el texto queda | `flutter test test/conversaciones/unidad/cola_de_envio_test.dart` | HECHO (`evidencia/l3-s1-m7-cola.txt`, con toda `unidad/`) |

### S2 = H3.S3.M2 — Lista de chats y entrada «Escribir al socio»
**CA:** lista con no leídos, último mensaje y hora; cuatro estados; `BotonEscribirAlSocio` inicia (o reusa) y navega.
**DoD:** `flutter test test/conversaciones/widget/lista_test.dart test/conversaciones/widget/boton_escribir_test.dart`.
**Estado:** HECHO (`evidencia/l3-s2-m3-boton.txt` corre toda `widget/`).

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S2.M1 | Organismo `FilaDeChat` (avatar, nombre, último mensaje, hora, no leídos con texto) | semántica dice «3 sin leer»; ≥ 48 dp | `cd packages/diseno_flutter && flutter test test/widget/chat/fila_de_chat_test.dart` | HECHO (`evidencia/l3-s2-m1-fila.txt`) |
| L3.S2.M2 | Pantalla «Mensajes» con cargando/datos/vacío/error y ruta `/conversaciones` | los cuatro estados se ven | `flutter test test/conversaciones/widget/lista_test.dart` | HECHO (`evidencia/l3-s2-m2-lista.txt`; además `FalloDelChat` es `ErrorPresentable` con traza, y se quitó del comentario de `coordenada.dart` el nombre que el gate `movil` marcaba) |
| L3.S2.M3 | `BotonEscribirAlSocio` + ruta `/conversaciones/:id` + enchufe en `navegacion/rutas.dart` | toca → `iniciarConversacion` → navega; error → mensaje accionable | `flutter test test/conversaciones/widget/boton_escribir_test.dart` | HECHO (`evidencia/l3-s2-m3-boton.txt`; el hilo por ahora resuelve solo su encabezado, S3.M4 lo completa) |

### S3 = H3.S3.M3 — Conversación: burbujas, estados, reacciones, borrar
**CA:** burbujas con estado en texto (enviando/enviado/entregado/visto/no se envió), «Mensaje eliminado» y «Mensaje
retirado por moderación»; reacciones accesibles; borrar para mí / para todos con tiempo restante.
**DoD:** widget tests del organismo y de la pantalla + goldens claro/oscuro.
**Estado:** HECHO para los widget tests (M1–M4); los goldens se cierran en L3.S7.M1.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S3.M1 | Organismo `BurbujaDeMensaje` (texto + pie de estado en palabras, borrado/retirado, reacciones) | estado legible sin color | `flutter test test/widget/chat/burbuja_test.dart` (diseno) | HECHO (`evidencia/l3-s3-m1-burbuja.txt`) |
| L3.S3.M2 | Organismo `SelectorDeReacciones` (6, cada una con nombre accesible, ≥ 48 dp) | `ME_GUSTA` se anuncia «Me gusta» | `flutter test test/widget/chat/selector_de_reacciones_test.dart` (diseno) | HECHO (`evidencia/l3-s3-m2-reacciones.txt`; corrige además la acción tap de `FilaDeChat` para el lector) |
| L3.S3.M3 | Estado del hilo (Riverpod) que une REST + socket + cola de envío | evento en vivo aparece; hueco se pide | `flutter test test/conversaciones/unidad/hilo_test.dart` | HECHO (`evidencia/l3-s3-m3-hilo.txt`) |
| L3.S3.M4 | Pantalla de conversación (cuatro estados) + hoja de acciones del mensaje (reaccionar, borrar con tiempo restante, denunciar) | borrar para todos dice «te quedan N min» | `flutter test test/conversaciones/widget/conversacion_test.dart` | HECHO (`evidencia/l3-s3-m4-conversacion.txt`; «Denunciar» abre la hoja de S6.M2 por callback) |
| L3.S3.M5 | (agregada en ejecución) Enchufar el `ConductorDelCanal` al hilo en la app (URL `wss` desde el gateway, ordenador compartido para `reanudar`, socket autoDispose) | el hilo recibe un `evento` del socket real (`web_socket_channel`) contra el servidor WS local | `flutter test test/conversaciones/unidad/canal_en_app_test.dart` | HECHO (`evidencia/l3-s3-m5-canal-en-app.txt`) |

### S4 = H3.S3.M4 — Adjuntos: galería, cámara (instantánea), audio
**CA:** galería e instantánea suben por `subirAdjunto` y envían; audio: mantener para grabar, soltar para enviar,
deslizar para cancelar, tope 5 min; reproductor con avance; permiso denegado explica y ofrece Ajustes.
**DoD:** widget tests de la barra de composición, del reproductor y de los avisos de permiso.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S4.M1 | Organismo `BarraDeComposicion` (texto, adjuntar, enviar o micrófono, gesto de grabar) | mantener → grabar, soltar → enviar, deslizar → cancelar | `flutter test test/widget/chat/barra_de_composicion_test.dart` (diseno) | HECHO (`evidencia/l3-s4-m1-barra.txt`) |
| L3.S4.M2 | Organismo `ReproductorDeAudio` (tonto: reproducir/pausa, avance, duración) | semántica «Reproducir audio de 0:42» | `flutter test test/widget/chat/reproductor_de_audio_test.dart` (diseno) | HECHO (`evidencia/l3-s4-m2-reproductor.txt`) |
| L3.S4.M3 | Puerto `GrabadoraDeAudio` + adaptador `record` + tope 5 min; reproducción `just_audio` detrás de puerto | a los 5 min corta y envía; sin permiso → aviso | `flutter test test/conversaciones/unidad/grabacion_test.dart` | HECHO (`evidencia/l3-s4-m3-grabacion.txt`) |
| L3.S4.M4 | Envío de imagen/instantánea/audio (subir → enviar), 422 adjunto y aviso de permiso con Ajustes | 422 → mensaje accionable, adjunto conservado | `flutter test test/conversaciones/widget/adjuntos_test.dart` | HECHO (`evidencia/l3-s4-m4-adjuntos.txt`) |
| L3.S4.M5 | (agregada en ejecución) Ver lo recibido: foto por URL temporal (`verAdjunto`) y audio con `ReproductorDeAudio` dentro de la burbuja | la foto se pide por `verAdjunto`; el audio alterna reproducir/pausa | `flutter test test/conversaciones/widget/contenido_test.dart` | HECHO (`evidencia/l3-s4-m5-contenido.txt`) |

### S5 = H3.S3.M5 — Ubicación: mapa OSM, GPS o punto elegido, texto, abrir en Maps
**CA:** «Mi ubicación» (GPS) o punto elegido en el mapa con atribución OSM; texto opcional; tarjeta en la burbuja con
«Abrir en Google Maps / Apple Maps»; sin permiso → elegir en el mapa.
**DoD:** widget tests de la tarjeta y de la pantalla del mapa.

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S5.M1 | Organismo `TarjetaDeUbicacion` (vista previa inyectada, etiqueta, coordenadas, abrir en…) | dos acciones con nombre accesible | `flutter test test/widget/chat/tarjeta_de_ubicacion_test.dart` (diseno) | HECHO (`evidencia/l3-s5-m1-tarjeta.txt`) |
| L3.S5.M2 | Puerto `UbicacionDelDispositivo` + adaptador `geolocator` | permiso denegado → `null` con motivo, nunca lanza | `flutter test test/conversaciones/unidad/ubicacion_test.dart` | HECHO (`evidencia/l3-s5-m2-ubicacion.txt`) |
| L3.S5.M3 | Pantalla «Enviar ubicación» con `flutter_map` (teselas OSM, atribución, User-Agent propio) | sin GPS → el mapa centrado por omisión y punto elegible | `flutter test test/conversaciones/widget/ubicacion_test.dart` | HECHO (`evidencia/l3-s5-m3-mapa.txt`; incluye la tarjeta en la burbuja y «Abrir en Google Maps») |

### S6 = H3.S3.M6 — Preferencias: bloquear, silenciar, visto (conversación y global), denunciar
**CA:** los interruptores muestran lo que devuelve el servidor; si falla, vuelven al valor anterior y lo dicen.
**DoD:** widget tests.
**Estado:** HECHO (M1, M2).

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S6.M1 | Pantalla de preferencias de la conversación (bloquear/desbloquear, silenciar 8 h/1 semana/siempre, visto) | fallo del servidor → revierte y avisa | `flutter test test/conversaciones/widget/preferencias_test.dart` | HECHO (`evidencia/l3-s6-m1-preferencias.txt`; ruta `/conversaciones/:id/ajustes` desde el encabezado del hilo) |
| L3.S6.M2 | Visto global (desde la lista) + hoja de denuncia con motivo | `AP-CU157-02` → «Ya denunciaste este mensaje» | `flutter test test/conversaciones/widget/denuncia_test.dart` | HECHO (`evidencia/l3-s6-m2-denuncia.txt`) |

### S7 = verificación del lote

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S7.M1 | Goldens Linux claro/oscuro de los organismos y de las vistas | generados y mirados | `flutter test --update-goldens test/goldens/chat` y `test/goldens/conversaciones` y luego sin `--update` | HECHO (`evidencia/l3-s7-m1-goldens.txt`; CI «App — goldens (Linux)» es el árbitro) |
| L3.S7.M2 | Capturas 360×800, 768×1024, 1280×800 × claro/oscuro: lista, conversación con los 6 tipos, grabando, mapa | 24 PNG mirados | `flutter test test/conversaciones/capturas_test.dart` | HECHO (`evidencia/l3-s7-m2-capturas.txt`, `evidencia/capturas/`) |
| L3.S7.M3 | DoD completo del lote: format, analyze --fatal-infos, tests, gate `verificar_frontend.py` | todo EXIT=0 | comandos del DoD de L3 | HECHO (`evidencia/l3-s7-m3-dod.txt`: format, analyze --fatal-infos, 158 tests de `test/conversaciones`, 21 de `test/widget/chat`, gates `movil` y `diseno`, todo EXIT=0) |
| L3.S7.M4 | REPORTE + PR a `dev` «MKT Ola 3 · L3: el chat en la app» | PR abierto, no draft, sin merge | `gh api repos/.../pulls` | HECHO (PR #640 a `dev`, no draft, sin merge; aviso en #619) |

### S9 = arreglos de la revisión R0 (veredicto FAIL en #640 / PR #648, head revisado `b2e8497e6`)

**CA del bloque:** los hallazgos 1 a 7 arreglados de raíz con un test que falla antes y pasa después; 8 a 11 arreglados
o registrados con razón; PR sin conflicto con `dev`; CI del nuevo head toda verde (incluida «App — goldens (Linux)»).
**DoD del bloque:** `flutter analyze`, `flutter test` en `apps/movil` y `packages/diseno_flutter`, goldens Linux,
`testBarrido` y `verificar_criterios`, `gh pr checks 640` en verde; comentario `## LISTO PARA R1` en #640.

| ID | Hallazgo R0 | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| L3.S9.M0 | Merge `origin/dev` + `origin/claude/marketplace-ola3-plan` | merge sin conflictos pendientes; generados regenerados, no a mano | `git merge` + `git diff --check` + `pub get --enforce-lockfile` | HECHO (merge de #619 `a88524248` y de `dev` sin conflictos: `7c06f16a3`, `42da06f2d`) |
| L3.S9.M1 | 1 (ALTA) capturas en `test/` contra PNG ignorados | `flutter test test/conversaciones` en checkout limpio sin «non-existent file» | `flutter test test/conversaciones` EXIT=0 en árbol limpio | HECHO (`evidencia/l3-s9-m1-capturas.txt`: antes +138 -24; después +139 sin PNG; capturas movidas a `test/capturas/conversaciones_capturas_test.dart`, patrón existente) |
| L3.S9.M2 | 2 (ALTA) `ExcludeSemantics` tapa el contenido de la burbuja | dentro de la burbuja hay ≥1 nodo «Reproducir audio» y la ubicación es alcanzable | `flutter test test/widget/chat` (test nuevo audio+ubicación) | HECHO (`evidencia/l3-s9-m2-semantica.txt`: antes -2; después +25 paquete y +4 app) |
| L3.S9.M3 | 3 (ALTA) eco del socket con mismo `idCliente` no saca el pendiente | tras POST caído + `mensajeNuevo` propio: `pendientes=0`, una sola burbuja, reintento cortado | `flutter test test/conversaciones/estado` (R0-A) | HECHO (`evidencia/l3-s9-m3-eco.txt`: antes -2; después +2 y suite del lote verde) |
| L3.S9.M4 | 4 (MEDIA) cola y borrador se pierden al salir del hilo | al volver al hilo el envío 409 sigue en la cola y el borrador está | `flutter test test/conversaciones` (R0-D) | HECHO (`evidencia/l3-s9-m4-persistencia.txt`: antes 0 «lo mío» al volver; después +1 y suite +138) |
| L3.S9.M5 | 5 (MEDIA) evento durante `_cargar` se pierde | evento recibido durante la carga aparece después de cargar (`secuencias=[1,2,3]`) | `flutter test test/conversaciones/estado` (R0-B) | HECHO (`evidencia/l3-s9-m5-bufer.txt`: antes [1, 2]; después [1, 2, 3] en carga y en recargar; 4 casos correcto/límite/inválido) |
| L3.S9.M6 | 6 (MEDIA) sin paginación | lista e hilo piden la página anterior por cursor al llegar al tope; test de 3 páginas | `flutter test test/conversaciones` (paginación) | HECHO (`evidencia/l3-s9-m6-paginacion.txt`: hilo por antesDeSecuencia y lista por cursor, 3 páginas en unidad y widget; suite +155) |
| L3.S9.M7 | 7 (MEDIA) permisos y errores: cámara negada, motivo del fallo, «Editar», 413 | cámara negada → aviso con Ajustes y cámara trasera; burbuja fallida muestra motivo, «Reintentar» solo si reintentable, «Editar» recupera; 413 → `adjuntoNoAdmitido` | `flutter test test/conversaciones` (tests nuevos) | HECHO (`evidencia/l3-s9-m7-permisos-fallos.txt`: +10 tests nuevos de app, +5 del paquete; suite +166) |
| L3.S9.M8 | 8 (BAJA) vigilancia de ping | 60 s sin marco → cierre 4000 y reconexión | `flutter test test/conversaciones` (canal) | HECHO (`evidencia/l3-s9-m8-ping.txt`: 3 casos contra servidor WS local; suite +169) |
| L3.S9.M9 | 9 (BAJA) adaptador REST a mano | test que parsea TODOS los ejemplos del simulado | `flutter test test/conversaciones` (contrato) | HECHO (`evidencia/l3-s9-m9-contrato.txt`: +103 casos sobre los 27 ejemplos; mutación demostrada) |
| L3.S9.M10 | 10 (BAJA) justificación de dependencias sin tamaño ni superficie | tabla con tamaño, licencia y superficie por dependencia en el REPORTE | revisión del REPORTE | HECHO (tabla con tamaño, licencia, mantenimiento y superficie en `REPORTE.md`; tamaño de `lib/` medido en el caché de pub, no el peso del APK) |
| L3.S9.M11 | 11 (BAJA) burbujas no se espejan en RTL | burbujas usan `AlignmentDirectional`/`BorderRadiusDirectional`; test RTL | `flutter test test/widget/chat` (RTL) | HECHO (`evidencia/l3-s9-m11-rtl.txt`: antes -2, después +4) |
| L3.S9.M12 | Verificación local completa + CI verde + comentario `LISTO PARA R1` | todo EXIT=0 y checks verdes | analyze, tests, goldens, verificar_frontend/criterios, `gh pr checks` | HECHO (`evidencia/l3-s9-m12-ci.txt`: local verde; CI verde salvo OSV-Scanner, demostrado ajeno: yarn.lock idéntico a dev) |

### S8 = fuera del lote (declarado)

| ID | Microtarea | Estado |
|---|---|---|
| H3.S3.M7 | Insertar `BotonEscribirAlSocio` en la página del socio y en el producto (`pantallas/alianzas/`, Ola 1) | PENDIENTE (TODO): se hace después del merge del L3 de la Ola 1, PR aparte · Reverificado 2026-12-07: la condición de espera ya se cumplió (`apps/movil/lib/pantallas/alianzas/` existe en `dev`, Ola 1 L3 mergeada) pero `BotonEscribirAlSocio` sigue sin insertarse en la página del socio/producto (`grep` fuera de `pantallas/conversaciones`: 0 usos). Qué falta exactamente: insertar el botón con `socioId`/`publicacionId` y su test de widget (`flutter test test/pantallas/alianzas`); PR aparte, fuera del alcance de la conciliación (solo documentación) |

## Bitácora de relevo

- 2026-12-05 07:23 UTC: la sesión anterior se cortó por el límite de uso; quedaron empujados S0 y S1.M1–M4. Relevo:
  `git merge origin/claude/marketplace-ola3-plan` (R0, sin conflictos, `d07fe783e`) y se sigue desde L3.S1.M5.
  Desde acá, commit + push tras cada microtarea.
- Entorno: para que `dart analyze lib` compile hace falta `./gradlew generateOpenApiClients --no-parallel` + `bash
  apps/movil/scripts/generar-clientes.sh`. Regenerar deja modificados dos barriles versionados ajenos al lote
  (`clientes/dart/{nucleo-financiero,organizador}/lib/*.dart`): **no** se commitean (fuera de lista); se avisa en el REPORTE.
- 2026-12-05 (relevo 2, tras los cortes de 07:23 y 14:36 UTC): rama retomada desde `origin/claude/mkt-ola3-L3-app`
  (`b43d59d7b`, S1.M1–M5 empujadas); `git merge origin/claude/marketplace-ola3-plan` → «Already up to date».
  Entorno nuevo: Flutter 3.44.8 instalado en `/opt/flutter`; `repo.yarnpkg.com` responde 403 en el proxy, así que los
  generados (`tokens`, `diseno_flutter/lib/tokens`, clientes Dart) se produjeron corriendo los scripts de cada
  `package.json` con node/dart directos (mismos comandos, sin yarn). Se sigue desde L3.S1.M6.

## Doble declarado (regla 65)

- **REST**: `packages/simulado/ejemplos/conversaciones/*.json` (generados del YAML 0.1.0) + `http_mock_adapter` en las
  pruebas. **Socket**: `test/conversaciones/apoyo/canal_falso.dart` (cumple `tiempo-real-v1.md`) y un servidor
  WebSocket local de `dart:io` para el adaptador real.
- Tres niveles: **correcto** (enviar, recibir, reanudar), **límite** (lista vacía, 50 mensajes, versión con hueco,
  audio de 5 min, mapa sin GPS), **inválido** (4401, 1009, 409 bloqueada, 422 adjunto, 429 con Retry-After, red caída).
- Nada se declara verificado contra TEST hasta que L1 y L2 estén desplegados.

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Versiones de plugins nuevos incompatibles con Flutter 3.44.8 / Dart 3.12 | no resuelve `pub get` | fijar la última compatible con `flutter pub add` y anotar la versión resuelta |
| Plugins nativos sin dispositivo | grabar, GPS y teselas no se ejercitan en Linux | puertos + dobles; verificación en dispositivo queda en «No cubierto» |
| La CI no corre `test/conversaciones` (B2) | regresión invisible | evidencia local literal + pedido a la orquestadora |
