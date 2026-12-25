# Reporte — Ola 3 · L3: el chat del cliente en la app Flutter

> **AVANCE: 42 / 43 — 97,7 %.** (30 del lote original + 13 de la revisión R0 `L3.S9.M0–M12`; H3.S3.M7 PENDIENTE por diseño: es de la Ola 1.)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mkt-ola3-L3-app` (desde `origin/claude/marketplace-ola3-plan`, PR #619)
- Peldaño de evidencia alcanzado: **TESTED** contra dobles declarados (regla 65) + prueba visual (goldens Linux y 24
  capturas miradas). **No es VERIFIED**: L1 (servicio `conversaciones`) y L2 (tiempo real) no están desplegados; nada se
  verificó contra TEST ni en un teléfono.
- Relevo: dos cortes por límite de uso (07:23 y 14:36 UTC). Esta sesión retomó en L3.S1.M6; commit + push tras cada
  microtarea. `git merge origin/claude/marketplace-ola3-plan` → «Already up to date».

## Revisión R0 (veredicto FAIL, PR #648) — corregida en `L3.S9`

| Hallazgo R0 | ID | Evidencia |
|---|---|---|
| 1 ALTA capturas contra PNG ignorados | L3.S9.M1 | `l3-s9-m1-capturas.txt` |
| 2 ALTA el lector de pantalla no llega al contenido | L3.S9.M2 | `l3-s9-m2-semantica.txt` |
| 3 ALTA el eco del socket no saca el pendiente | L3.S9.M3 | `l3-s9-m3-eco.txt` |
| 4 MEDIA cola y borrador se pierden al salir | L3.S9.M4 | `l3-s9-m4-persistencia.txt` |
| 5 MEDIA evento durante la carga se pierde | L3.S9.M5 | `l3-s9-m5-bufer.txt` |
| 6 MEDIA sin paginación | L3.S9.M6 | `l3-s9-m6-paginacion.txt` |
| 7 MEDIA permisos y errores | L3.S9.M7 | `l3-s9-m7-permisos-fallos.txt` |
| 8 BAJA vigilancia de ping | L3.S9.M8 | `l3-s9-m8-ping.txt` |
| 9 BAJA adaptador a mano sin prueba de todos los ejemplos | L3.S9.M9 | `l3-s9-m9-contrato.txt` |
| 10 BAJA dependencias sin tamaño ni superficie | L3.S9.M10 | tabla de este reporte |
| 11 BAJA RTL | L3.S9.M11 | `l3-s9-m11-rtl.txt` |
| Merge con `dev` y generados | L3.S9.M0 · M12 | `l3-s9-m12-ci.txt` |

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| L3.S1.M1–M5 | Modelo y lectura estricta 0.1.0, coordenada de 5 decimales, ordenador por versión, autómata de conexión, marcos + adaptador `web_socket_channel` | `flutter test test/conversaciones/unidad` | PASS · `evidencia/l3-s1-m1…m5` (sesiones previas) |
| L3.S1.M6 | Puerto REST + adaptador Dio; 401/404/409/422/429 (Retry-After)/503/red caída → `FalloDelChat` tipado | `flutter test test/conversaciones/unidad/api_test.dart` | PASS · `l3-s1-m6-api.txt` |
| L3.S1.M7 | Cola de envío: `idCliente` antes del 1.er intento, mismo id en reintentos, texto preservado ante 409/422 | `…/unidad/cola_de_envio_test.dart` | PASS · `l3-s1-m7-cola.txt` |
| L3.S2.M1 | `FilaDeChat` («3 sin leer» en texto, ≥ 48 dp, acción tap para el lector) | diseno `test/widget/chat/fila_de_chat_test.dart` | PASS · `l3-s2-m1-fila.txt` |
| L3.S2.M2 | «Mensajes» con cargando/datos/vacío (orienta a la tienda)/error accionable con referencia | `…/widget/lista_test.dart` | PASS · `l3-s2-m2-lista.txt` |
| L3.S2.M3 | `BotonEscribirAlSocio` (sin doble envío) + rutas `/conversaciones`, `/conversaciones/:id` enchufadas en `navegacion/rutas.dart` | `…/widget/boton_escribir_test.dart` | PASS · `l3-s2-m3-boton.txt` |
| L3.S3.M1 | `BurbujaDeMensaje`: enviando/enviado/entregado/visto/no se envió en palabras; eliminado/retirado | diseno `burbuja_test.dart` | PASS · `l3-s3-m1-burbuja.txt` |
| L3.S3.M2 | `SelectorDeReacciones` (6, nombre accesible, 48 dp) | diseno `selector_de_reacciones_test.dart` | PASS · `l3-s3-m2-reacciones.txt` |
| L3.S3.M3 | Estado del hilo: REST + eventos en vivo con dedupe y hueco por versión + cola | `…/unidad/hilo_test.dart` | PASS · `l3-s3-m3-hilo.txt` |
| L3.S3.M4 | Hilo con 4 estados; hoja de acciones (reaccionar, borrar para mí / para todos con «te quedan N min», denunciar) | `…/widget/conversacion_test.dart` | PASS · `l3-s3-m4-conversacion.txt` |
| L3.S3.M5 | (agregada) Canal en vivo enchufado al hilo en la app: `wss` desde el gateway, `reanudar` compartido, socket autoDispose | `…/unidad/canal_en_app_test.dart` | PASS · `l3-s3-m5-canal-en-app.txt` |
| L3.S4.M1 | `BarraDeComposicion`: mantener graba, soltar envía, deslizar cancela; alternativa por toque | diseno `barra_de_composicion_test.dart` | PASS · `l3-s4-m1-barra.txt` |
| L3.S4.M2 | `ReproductorDeAudio` («Reproducir audio de 0:42») | diseno `reproductor_de_audio_test.dart` | PASS · `l3-s4-m2-reproductor.txt` |
| L3.S4.M3 | Puerto `GrabadoraDeAudio` + `record`, tope 5 min que corta y envía; reproducción `just_audio` detrás de puerto | `…/unidad/grabacion_test.dart` | PASS · `l3-s4-m3-grabacion.txt` |
| L3.S4.M4 | Galería, instantánea y audio (subir → enviar); 422 accionable; sin red → «Reintentar» con el mismo archivo; sin micrófono → Ajustes | `…/widget/adjuntos_test.dart` | PASS · `l3-s4-m4-adjuntos.txt` |
| L3.S4.M5 | (agregada) Foto por URL temporal con respaldo, audio recibido con reproductor | `…/widget/contenido_test.dart` | PASS · `l3-s4-m5-contenido.txt` |
| L3.S5.M1 | `TarjetaDeUbicacion` (Google / Apple Maps con nombre accesible) | diseno `tarjeta_de_ubicacion_test.dart` | PASS · `l3-s5-m1-tarjeta.txt` |
| L3.S5.M2 | Puerto `UbicacionDelDispositivo` + `geolocator` que nunca lanza (motivo); enteros, nunca `double` fuera del adaptador | `…/unidad/ubicacion_test.dart` | PASS · `l3-s5-m2-ubicacion.txt` |
| L3.S5.M3 | «Enviar ubicación»: mapa OSM con atribución visible y User-Agent propio; GPS o punto tocado; texto opcional | `…/widget/ubicacion_test.dart` | PASS · `l3-s5-m3-mapa.txt` |
| L3.S6.M1 | Ajustes de la conversación (bloquear, silenciar 8 h/1 semana/siempre, visto): muestran lo del servidor, revierten ante fallo | `…/widget/preferencias_test.dart` | PASS · `l3-s6-m1-preferencias.txt` |
| L3.S6.M2 | Visto global desde la lista; denuncia con motivo; `AP-CU158-02` → «Ya denunciaste este mensaje.» conservando lo escrito | `…/widget/denuncia_test.dart` | PASS · `l3-s6-m2-denuncia.txt` |
| L3.S7.M1 | Goldens Linux claro/oscuro (organismos; lista; conversación) | `flutter test test/goldens/chat` · `test/goldens/conversaciones` | PASS · `l3-s7-m1-goldens.txt` |
| L3.S7.M2 | 24 capturas (4 vistas × 3 viewports × 2 temas), miradas | `flutter test test/conversaciones/capturas_test.dart` | PASS · `l3-s7-m2-capturas.txt` |
| L3.S7.M3 | DoD del lote: format, analyze `--fatal-infos`, 158 tests app + 21 widget diseño, gates `movil` y `diseno` | comandos del DoD | PASS · `l3-s7-m3-dod.txt` |
| L3.S7.M4 | Este reporte + PR a `dev` | `gh api repos/…/pulls` | PASS · PR #640, aviso en #619 |

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H3.S3.M7 | PENDIENTE (TODO) | Insertar `BotonEscribirAlSocio(socioId:, publicacionId:)` en la página del socio y del producto (`pantallas/alianzas/`, Ola 1). Se hace en PR aparte. **Actualización 2026-12-07:** el merge del L3 de la Ola 1 ya ocurrió (`apps/movil/lib/pantallas/alianzas/` está en `dev`); el botón sigue sin insertarse (0 usos fuera de `pantallas/conversaciones`) → ya no espera a nadie, solo falta hacerlo y probarlo. |

## Evidencia

Índice en `evidencia/` (salidas literales, una por microtarea). Extracto del DoD (`l3-s7-m3-dod.txt`):

```text
$ (cd packages/diseno_flutter && flutter test test/widget/chat)
00:03 +21: All tests passed!
EXIT=0
$ (cd apps/movil && dart format --set-exit-if-changed lib test)
Formatted 882 files (0 changed) in 1.54 seconds.
EXIT=0
$ (cd apps/movil && dart analyze --fatal-infos)
No issues found!
EXIT=0
$ (cd apps/movil && flutter test test/conversaciones)
00:16 +158: All tests passed!
EXIT=0
$ (cd . && python3 scripts/verificar_frontend.py movil)   → EXIT=0
$ (cd . && python3 scripts/verificar_frontend.py diseno)  → EXIT=0
```

Capturas: `evidencia/capturas/*.png` **no se versionan** (`.gitignore:92` ignora `**/evidencia/**/*.png`); se regeneran
con `cd apps/movil && flutter test --update-goldens test/conversaciones/capturas_test.dart`. Los goldens sí están
versionados en `packages/diseno_flutter/test/goldens/chat/imagenes/` y `apps/movil/test/goldens/conversaciones/imagenes/`.

### Doble declarado (regla 65) y tres niveles

- REST: `ApiFalsa` (ejemplos del simulado 0.1.0) y `http_mock_adapter` sobre el `Dio` real de la app.
- Socket: `StreamController` de marcos (hilo) y **servidor WebSocket local** de `dart:io` con el adaptador real.
- Hardware: cámara, micrófono, GPS (`GeolocatorPlatform` falso con el adaptador real), Ajustes, apertura de mapas, reproductor.
- Correcto: enviar/recibir/reanudar, evento en vivo, adjuntos, ubicación. Límite: lista vacía, 50 mensajes, versión con
  hueco, evento repetido, audio de 5 min (corte automático), mapa sin GPS, polo/antimeridiano. Inválido: 4401/1009 (S1),
  409 bloqueada, 422 adjunto, 429 con `Retry-After`, 503, red caída, 409 fuera del feed → recarga, `AP-CU157-01`,
  `AP-CU158-02`, contrato roto → `FormatException`.

## No cubierto

- **Todo contra el servicio real**: L1/L2 sin desplegar. Nada se declara verificado contra TEST (peldaño TESTED).
- **Plugins en dispositivo**: `record`, `just_audio`, `geolocator`, `url_launcher`, cámara y teselas OSM reales no se
  ejercitaron (sin teléfono ni red de teselas en el contenedor). Solo compilan (`dart analyze`) y su contrato está doblado.
- La CI no corre `test/conversaciones` (B2): `apps/movil/package.json` `test:front` no incluye esa carpeta.
- Lector de pantalla real (TalkBack/VoiceOver): solo semántica verificada por widget test.
- Goldens de macOS (`goldens-macos.yml`): no se generaron.
- Emoji de reacciones en goldens/capturas salen como caja (sin fuente de emoji en el entorno de prueba).
- El mapa sin teselas muestra la grilla de reserva de flutter_map; con red, OSM es claro también en tema oscuro.
- Cámara: el aviso con Ajustes se ejercita contra `PermisoDeCamaraFalso` (regla 65); el diálogo real del sistema y la
  cámara trasera en un teléfono no se probaron. La trasera se pide con `esDocumento: true` (único parámetro del puerto
  `Camara` que elige el lente; cambiar el puerto está fuera de la lista L3).
- Vigilancia de ping: se probó con plazo inyectado de 300 ms contra un servidor WebSocket local, no con los 60 s reales.
- RTL: probado en el widget; la app no tiene localización RTL todavía (sin capturas RTL).
- El tope de 10 MiB del adjunto (N-4) está en la app; el 413 del servidor real no se ejerció.
- Web: `GrabadoraDeAudioRecord` usa `Directory.systemTemp` (solo Android/iOS).

## Desvíos del plan

- Agregadas: **L3.S3.M5** (el socket no estaba enchufado al hilo en la app; solo en pruebas) y **L3.S4.M5** (ver lo recibido).
- «Denunciar» de S3.M4 abre la hoja que se construyó en S6.M2 (callback).
- Envío siempre por REST (idempotente por `idCliente`); el socket se usa para recibir. El marco `enviar` existe sin usarse.
- Entorno: Flutter 3.44.8 instalado en `/opt/flutter`; `repo.yarnpkg.com` da 403 en el proxy, así que los generados se
  hicieron con los mismos scripts sin yarn y `./gradlew generateOpenApiClients --no-parallel`. Eso dejó modificados dos
  barriles ajenos (`clientes/dart/{nucleo-financiero,organizador}/lib/*.dart`): **no** se commitearon.
- `dart format` en S7.M2: sin cambios fuera del lote.

## Riesgos residuales y deuda

- Hallazgos corregidos en el camino (PRODUCT_BUG): pie de burbuja desbordaba con letra ×2; `excludeSemantics` quitaba
  la acción tap al lector (selector y fila); el `Tooltip` de `BotonIcono` se quedaba con el gesto de mantener (botón de
  micrófono propio); el detector salía del árbol al empezar a grabar (clave estable); `Uri.replace(query: null)`
  conservaba la query en la URL del socket; burbuja y foto sin tope de ancho en tablet/escritorio.
- `datos/api_de_conversaciones_dio.dart` es un adaptador propio (B1); cuando exista el cliente Dart generado de
  `conversaciones`, reemplazarlo detrás del mismo puerto.
- El ordenador de eventos es compartido por sesión; el `reanudar` manda como máximo 200 conversaciones.

## Decisiones y ambigüedades (a confirmar con la orquestadora de la Ola 3)

| # | Ambigüedad | Supuesto | Confirmar con |
|---|---|---|---|
| B1 | Cliente Dart generado de `conversaciones` exige archivos fuera de la lista L3 | Adaptador Dio propio contra el YAML 0.1.0 | Orquestadora: agregar `conversaciones` a `generar-clientes.sh` y versionar su `pubspec.yaml` + barril |
| B2 | `test:front` no corre `test/conversaciones` | Evidencia local | Orquestadora: agregar `test/conversaciones` a `apps/movil/package.json` |
| B3 | Reproductor y «Abrir en Maps» sin puerto en la lista | Puertos y adaptadores en `pantallas/conversaciones/{dominio,infraestructura}` | Orquestadora |
| B6 | Dónde viaja la espera de 4429 | Entero en el motivo; si no, 30 s | L2 |
| B8 | Centro del mapa sin GPS | La Paz `-16.50000, -68.15000` | Producto |
| B5 | Ventana de borrado | 1 h en la app; manda `AP-CU157-01` del servidor | L1 |

### Dependencias nuevas (regla 90.4.2)

«Tamaño» es el código Dart que se compila (`lib/` del paquete publicado en pub.dev, medido en el caché de `pub get`) y
el total del paquete con ejemplos y nativos; **no** es el peso en el APK/IPA, que no se midió. «Superficie» es lo que
el paquete abre en la app: red, permisos, código nativo.

| Paquete (resuelta) | Qué resuelve | Tamaño (`lib/` / total) | Licencia | Mantenimiento | Superficie que abre |
|---|---|---|---|---|---|
| `web_socket_channel` 3.0.3 | Canal en vivo con subprotocolo `aportaya.chat.v1` | 56 KB / 124 KB | BSD-3 | Equipo de Dart | Un socket saliente `wss://` al gateway; sin permisos ni código nativo. El boleto va en el primer marco, nunca en la URL |
| `flutter_map` 8.4.0 | Mapa OSM sin clave, atribución y User-Agent propio | 1,1 MB / 3,3 MB | BSD-3 | fleaflet, activo | Pide teselas a `tile.openstreetmap.org` (la IP del teléfono llega a OSM); sin permisos; Dart puro |
| `latlong2` 0.10.1 | Tipo `LatLng` del mapa (solo en la vista) | 80 KB / 5,2 MB (datos de prueba) | Apache-2.0 | fleaflet, activo | Ninguna: Dart puro, sin red |
| `record` 7.2.0 | Grabar AAC/m4a ≤ 5 min | 56 KB / 1,3 MB | BSD-3 | llfbandit, activo | Permiso de **micrófono** (`RECORD_AUDIO`, `NSMicrophoneUsageDescription`); código nativo en Android/iOS; el audio sale solo si la persona lo manda |
| `just_audio` 0.10.6 | Reproducir el audio por URL temporal | 168 KB / 1,6 MB | MIT | ryanheise, activo | Red hacia la URL temporal (5 min) del adjunto; código nativo (ExoPlayer/AVPlayer); sin permisos |
| `geolocator` 14.1.2 | GPS con estado de permiso | 20 KB / 1,1 MB | MIT | Baseflow, activo | Permiso de **ubicación** (`ACCESS_FINE_LOCATION`, `NSLocationWhenInUse…`); código nativo; la coordenada sale solo si la persona la envía |
| `url_launcher` 6.3.3 | Abrir Google/Apple Maps (ya era transitiva) | 56 KB / 1,0 MB | BSD-3 | Equipo de Flutter | Abre otra app o el navegador con una URL de mapas; sin permisos propios |
| `permission_handler` (ya estaba) | Pedir el permiso de cámara antes de la foto del chat (R0 #7) | — | MIT | Baseflow | Sin dependencia nueva: ya la usa `camara_en_vivo_plugin.dart` |

Alertas de vulnerabilidades (regla 90.4.3): OSV-Scanner no marca ninguna de estas dependencias de Flutter (ver el
comentario del PR sobre `minimatch`, que es de `yarn.lock` y no de este PR). El lockfile `pubspec.lock` va versionado.

Permisos: `RECORD_AUDIO`, `ACCESS_FINE_LOCATION` (Android) y `NSMicrophoneUsageDescription`,
`NSLocationWhenInUseUsageDescription` (iOS), con texto que dice para qué y qué pasa si se niega. Sin datos personales
en logs, reportes ni capturas (datos sintéticos).
